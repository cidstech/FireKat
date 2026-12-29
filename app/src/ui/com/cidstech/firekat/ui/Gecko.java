package com.cidstech.firekat.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import java.io.*;
import java.util.*;
import org.mozilla.geckoview.*;

/** Owns the single GeckoRuntime: startup preferences, live settings, uBlock Origin and other add-ons. */
final class Gecko {
    static final String UBO = "uBlock0@raymondhill.net";
    static GeckoRuntime runtime;
    static final LinkedHashMap<String, WebExtension> extensions = new LinkedHashMap<>();
    static final HashMap<String, WebExtension.Action> actions = new HashMap<>();
    static String uboError;
    /** The visible browser window, if any; extension callbacks are routed to it. */
    static BrowserActivity window;

    static boolean lowMemory(Context c) {
        return ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryClass() <= 128 || Build.VERSION.SDK_INT < 21;
    }

    static GeckoRuntime start(Context activity) {
        if (runtime != null) return runtime;
        Context c = activity.getApplicationContext();
        startLifecycle(c);
        ContentBlocking.Settings blocking = new ContentBlocking.Settings.Builder()
                .enhancedTrackingProtectionLevel(etp(c))
                .antiTracking(etp(c) == ContentBlocking.EtpLevel.NONE ? ContentBlocking.AntiTracking.NONE
                        : etp(c) == ContentBlocking.EtpLevel.STRICT ? ContentBlocking.AntiTracking.STRICT : ContentBlocking.AntiTracking.DEFAULT)
                .cookieBehavior(cookies(c)).cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
                .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT).build();
        GeckoRuntimeSettings.Builder b = new GeckoRuntimeSettings.Builder()
                .contentBlocking(blocking)
                .enterpriseRootsEnabled(true) // served by our EnterpriseRoots: bundled CAs + user CAs
                .aboutConfigEnabled(true).consoleOutput(false).webManifest(true).loginAutofillEnabled(true)
                // uBlock Origin needs so much address space that a 32-bit main process crashes with it inside.
                .extensionsProcessEnabled(!com.cidstech.firekat.boot.App.engine().abi.contains("64"))
                .javaScriptEnabled(Prefs.on(c, "js", true)).webFontsEnabled(Prefs.on(c, "fonts", true))
                .remoteDebuggingEnabled(Prefs.on(c, "debug", false))
                .forceUserScalableEnabled(Prefs.on(c, "force_zoom", true))
                .automaticFontSizeAdjustment(false).fontInflation(false).fontSizeFactor(Math.max(50, Prefs.num(c, "text", 100)) / 100f)
                .preferredColorScheme(scheme(c))
                .allowInsecureConnections(Prefs.on(c, "https_only", false) ? GeckoRuntimeSettings.HTTPS_ONLY : GeckoRuntimeSettings.ALLOW_ALL);
        String cfg = writeConfig(c);
        if (cfg != null) b.configFilePath(cfg);
        runtime = GeckoRuntime.create(c, b.build());
        runtime.getWebExtensionController().setPromptDelegate(Compat.installPrompt((ext, perms, answer) -> {
            if (window == null) answer.complete(false); else window.askInstall(ext, perms, answer);
        }));
        runtime.getWebExtensionController().setExtensionProcessDelegate(new WebExtensionController.ExtensionProcessDelegate() {
            // Gecko gives up on that process after a few crashes; browsing on without uBlock would be worse.
            @Override public void onDisabledProcessSpawning() { runtime.getWebExtensionController().enableExtensionProcessSpawning(); }
        });
        installUbo();
        refreshExtensions(null);
        return runtime;
    }

    /** Normally androidx.startup does this from a ContentProvider, which cannot see the grafted engine. */
    private static void startLifecycle(Context c) {
        // The init methods carry mangled names that vary by library version, so match on signature.
        for (String n : new String[] {"androidx.lifecycle.LifecycleDispatcher", "androidx.lifecycle.ProcessLifecycleOwner"}) {
            try {
                boolean ok = false;
                for (java.lang.reflect.Method f : Class.forName(n).getDeclaredMethods()) {
                    Class<?>[] p = f.getParameterTypes();
                    if (!f.getName().startsWith("init") || p.length != 1 || p[0] != Context.class || !java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    f.invoke(null, c);
                    ok = true;
                }
                if (!ok) Log.w("FireKat", "no lifecycle init in " + n);
            } catch (Exception e) { Log.w("FireKat", "lifecycle " + n, e); }
        }
    }

    /** Prefs with no GeckoView API go through its YAML config file, which is read at engine start. */
    private static String writeConfig(Context c) {
        LinkedHashMap<String, Object> p = new LinkedHashMap<>();
        p.put("security.tls.version.min", 3);   // TLS 1.2
        p.put("security.tls.version.max", 4);   // TLS 1.3
        p.put("extensions.webextensions.restrictedDomains", "\"\"");
        p.put("browser.sessionhistory.max_total_viewers", lowMemory(c) ? 0 : 3);
        p.put("media.autoplay.default", Prefs.on(c, "autoplay", false) ? 0 : 1);
        p.put("privacy.donottrackheader.enabled", Prefs.on(c, "gpc", true));
        p.put("privacy.globalprivacycontrol.enabled", Prefs.on(c, "gpc", true));
        int doh = Prefs.num(c, "doh", 0);
        p.put("network.trr.mode", doh == 0 ? 5 : 2);
        if (doh > 0) p.put("network.trr.uri", "\"" + (doh == 1 ? "https://mozilla.cloudflare-dns.com/dns-query" : doh == 2 ? "https://dns.quad9.net/dns-query" : "https://dns.adguard-dns.com/dns-query") + "\"");
        if (lowMemory(c)) {
            p.put("dom.ipc.processCount", 1);
            p.put("dom.ipc.processPrelaunch.enabled", false);
            p.put("browser.cache.memory.capacity", 4096);
            p.put("image.mem.surfacecache.max_size_kb", 32768);
            p.put("javascript.options.mem.gc_incremental_slice_ms", 20);
            p.put("general.smoothScroll", false);
        }
        if (Build.VERSION.SDK_INT < 26) {
            boolean gpu = useGpu(c);
            p.put("gfx.webrender.software", !gpu);
            p.put("gfx.webrender.all", gpu);
            p.put("gfx.webrender.dithering", false); // old Adreno compilers drop small gradients with it
            if (Build.VERSION.SDK_INT < 21) {
                p.put("layers.gpu-process.enabled", false); // touch scrolling fails with a separate GPU process
                p.put("fission.autostart", false);
                p.put("network.http.http3.enable", false);  // QUIC is slow without AES instructions
                p.put("browser.sessionhistory.max_entries", 25);
                p.put("javascript.options.mem.nursery.max_kb", 4096);
            }
        }
        StringBuilder sb = new StringBuilder("prefs:\n");
        for (Map.Entry<String, Object> e : p.entrySet()) sb.append("  ").append(e.getKey()).append(": ").append(e.getValue()).append('\n');
        File f = new File(c.getFilesDir(), "gecko-config.yaml");
        try {
            Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
            try { w.write(sb.toString()); } finally { w.close(); }
            return f.getPath();
        } catch (IOException e) { Log.e("FireKat", "config", e); return null; }
    }

    private static final String GPU_TRIES = "gpu_tries";
    private static boolean gpuOnTrial;

    /**
     * Gecko draws with OpenGL ES 3, which many old drivers get wrong. Android 5+ is trusted, and so is
     * Adreno 3xx on 4.4, which this engine's shaders were adapted to. If two starts in a row die before
     * a page appears, the CPU takes over until the setting is changed.
     */
    private static boolean useGpu(Context c) {
        int mode = Prefs.num(c, "drawing", 0);
        boolean gpu = mode == 1 || mode == 0 && (Build.VERSION.SDK_INT >= 21 || Build.VERSION.SDK_INT >= 19 && adreno3xx());
        int tries = Prefs.sp(c).getInt(GPU_TRIES, 0);
        if (!gpu || tries >= 2) return false;
        Prefs.sp(c).edit().putInt(GPU_TRIES, tries + 1).commit();
        gpuOnTrial = true;
        return true;
    }
    private static boolean adreno3xx() {
        return new File("/system/vendor/lib/libsc-a3xx.so").exists() || new File("/system/lib/libsc-a3xx.so").exists();
    }
    /** A page reached the screen, so the graphics driver works. */
    static void pageDrawn(Context c) {
        if (!gpuOnTrial) return;
        gpuOnTrial = false;
        Prefs.sp(c).edit().putInt(GPU_TRIES, 0).commit();
    }

    static int etp(Context c) {
        int v = Prefs.num(c, "etp", 1);
        return v == 0 ? ContentBlocking.EtpLevel.NONE : v == 2 ? ContentBlocking.EtpLevel.STRICT : ContentBlocking.EtpLevel.DEFAULT;
    }
    static int cookies(Context c) {
        int v = Prefs.num(c, "cookies", 0);
        return v == 1 ? ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY : v == 2 ? ContentBlocking.CookieBehavior.ACCEPT_NONE
                : v == 3 ? ContentBlocking.CookieBehavior.ACCEPT_ALL : ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS;
    }
    static int scheme(Context c) {
        return Prefs.on(c, "night", false) ? GeckoRuntimeSettings.COLOR_SCHEME_DARK : GeckoRuntimeSettings.COLOR_SCHEME_LIGHT;
    }

    /** Applies whatever can change without a restart. */
    static void applySettings(Context c) {
        if (runtime == null) return;
        GeckoRuntimeSettings s = runtime.getSettings();
        s.setJavaScriptEnabled(Prefs.on(c, "js", true)).setWebFontsEnabled(Prefs.on(c, "fonts", true))
                .setRemoteDebuggingEnabled(Prefs.on(c, "debug", false)).setFontSizeFactor(Math.max(50, Prefs.num(c, "text", 100)) / 100f)
                .setForceUserScalableEnabled(Prefs.on(c, "force_zoom", true)).setPreferredColorScheme(scheme(c))
                .setAllowInsecureConnections(Prefs.on(c, "https_only", false) ? GeckoRuntimeSettings.HTTPS_ONLY : GeckoRuntimeSettings.ALLOW_ALL);
        s.getContentBlocking().setEnhancedTrackingProtectionLevel(etp(c)).setCookieBehavior(cookies(c));
    }

    // ---- extensions ----

    static void installUbo() {
        // Built-in, so it needs no network and no signature check. ensureBuiltIn updates it with the app.
        runtime.getWebExtensionController().ensureBuiltIn("resource://android/assets/ubo/", UBO).accept(ext -> {
            uboError = null;
            adopt(ext);
            // Same default as other extensions would need the user to flip: also protect incognito tabs.
            runtime.getWebExtensionController().setAllowedInPrivateBrowsing(ext, true).accept(Gecko::adopt, e -> Log.w("FireKat", "uBO private", e));
        }, e -> { uboError = String.valueOf(e); Log.e("FireKat", "uBO install failed", e); });
    }

    static void refreshExtensions(Runnable done) {
        runtime.getWebExtensionController().list().accept(list -> {
            extensions.clear();
            if (list != null) for (WebExtension e : list) adopt(e);
            if (done != null) done.run();
        }, e -> { if (done != null) done.run(); });
    }

    static void adopt(WebExtension ext) {
        if (ext == null) return;
        extensions.put(ext.id, ext);
        ext.setActionDelegate(new WebExtension.ActionDelegate() {
            @Override public void onBrowserAction(WebExtension e, GeckoSession s, WebExtension.Action a) { actions.put(e.id, a); }
            @Override public GeckoResult<GeckoSession> onTogglePopup(WebExtension e, WebExtension.Action a) { return popup(e); }
            @Override public GeckoResult<GeckoSession> onOpenPopup(WebExtension e, WebExtension.Action a) { return popup(e); }
        });
        ext.setTabDelegate(new WebExtension.TabDelegate() {
            @Override public GeckoResult<GeckoSession> onNewTab(WebExtension e, WebExtension.CreateTabDetails d) {
                return window == null ? null : GeckoResult.fromValue(window.newTabForGecko(false, !Boolean.FALSE.equals(d.active)));
            }
            @Override public void onOpenOptionsPage(WebExtension e) {
                if (window != null && e.metaData.optionsPageUrl != null) window.openTab(e.metaData.optionsPageUrl, false, true);
            }
        });
        if (window != null) for (Tab t : window.tabs) t.attachExtension(ext);
    }

    static GeckoResult<GeckoSession> popup(WebExtension e) {
        return window == null ? null : GeckoResult.fromValue(window.showExtensionPopup(e));
    }

    /** The action as it applies to this tab: tab-specific values over the extension-wide default. */
    static WebExtension.Action action(WebExtension e, Tab t) {
        WebExtension.Action def = actions.get(e.id), own = t == null ? null : t.actions.get(e.id);
        return own == null ? def : def == null ? own : own.withDefault(def);
    }
}
