package com.cidstech.firekat.ui;

import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.preference.*;
import java.io.*;
import org.mozilla.geckoview.*;

/** Settings. Items marked "restart" are read only when the engine starts. */
@SuppressWarnings("deprecation")
public class SettingsActivity extends PreferenceActivity implements SharedPreferences.OnSharedPreferenceChangeListener, Root.BrowserLike {
    private PreferenceCategory cat;
    private static final String CA_URL = "https://curl.se/ca/cacert.pem", HOSTS_URL = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts";

    @Override protected boolean isValidFragment(String f) { return false; }
    @Override public Context context() { return this; }
    @Override public void post(Runnable r) { runOnUiThread(r); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        PreferenceScreen s = getPreferenceManager().createPreferenceScreen(this);
        setPreferenceScreen(s);
        category("Basics");
        list("search", "Search engine", Prefs.ENGINES, 0);
        EditTextPreference home = new EditTextPreference(this);
        home.setKey("home"); home.setTitle("Homepage"); home.setSummary("Leave empty for Kit's new tab page"); home.setDialogTitle("Homepage");
        cat.addPreference(home);
        check("suggest", "Search suggestions", "Sends what you type to DuckDuckGo. Never in incognito.", true);
        check("restore", "Restore tabs", "Bring back open tabs when FireKat starts", true);
        category("Display");
        list("text", "Text size", new String[] {"Small", "Normal", "Large", "Larger", "Huge"}, new String[] {"80", "100", "120", "150", "200"}, "100");
        if (android.os.Build.VERSION.SDK_INT < 26) list("drawing", "Page drawing (restart)", new String[] {"Automatic", "Graphics chip (faster)", "Processor (safer)"}, 0);
        check("night", "Night mode", "Dark interface, and ask sites for their dark theme", false);
        check("force_zoom", "Always allow zoom", "Even on sites that forbid it", true);
        check("awake", "Keep screen on", "Applies next time FireKat opens", false);
        category("Privacy and security");
        list("etp", "Tracking protection", new String[] {"Off", "Standard", "Strict"}, 1);
        list("cookies", "Cookies", new String[] {"Isolate third-party (recommended)", "Block third-party", "Block all", "Allow all"}, 0);
        check("https_only", "HTTPS-only mode", "Refuse unencrypted pages", false);
        list("doh", "Secure DNS (restart)", new String[] {"Off", "Cloudflare", "Quad9", "AdGuard (blocks ads)"}, 0);
        check("gpc", "Ask sites not to track (restart)", "Sends Do Not Track and Global Privacy Control", true);
        check("block_popups", "Ask before pop-ups", null, true);
        action("Clear browsing data", "History, cookies, cache and site data", this::clear);
        action("Update certificates", caDate(), this::updateCerts);
        category("Content");
        check("js", "JavaScript", null, true);
        check("fonts", "Web fonts", "Turn off to save memory and data", true);
        check("autoplay", "Autoplay with sound (restart)", null, false);
        check("bg_media", "Play media in background", null, true);
        category("Advanced");
        check("debug", "USB remote debugging", "Inspect pages from desktop Firefox", false);
        action("Restart engine", "Applies settings marked \u201crestart\u201d", () -> { startActivity(new Intent().setClassName(this, "com.cidstech.firekat.boot.SetupActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); restart(); });
        category("Root extras (optional)");
        action("Update system certificates", "Adds today's CA roots for every app on the device. Existing ones are kept.", () -> warn("This adds certificate files to /system. FireKat records them so they can be removed again.", () -> Root.installCerts(this, this::rootDone)));
        action("Undo system certificates", null, () -> { if (Root.canUndoCerts(this)) Root.undoCerts(this, this::rootDone); else Ui.toast(this, "Nothing to undo"); });
        action("Block ads in every app", "Installs StevenBlack's hosts list", () -> warn("This replaces /system/etc/hosts. The original is kept beside it and can be restored.", this::hosts));
        action("Restore original hosts file", null, () -> Root.undoHosts(this, this::rootDone));
    }

    private void category(String t) { cat = new PreferenceCategory(this); cat.setTitle(t); getPreferenceScreen().addPreference(cat); }
    private void check(String k, String t, String sum, boolean def) {
        CheckBoxPreference p = new CheckBoxPreference(this);
        p.setKey(k); p.setTitle(t); p.setSummary(sum); p.setDefaultValue(def);
        cat.addPreference(p);
    }
    private void list(String k, String t, String[] names, int def) {
        String[] v = new String[names.length];
        for (int i = 0; i < v.length; i++) v[i] = "" + i;
        list(k, t, names, v, "" + def);
    }
    private void list(String k, String t, String[] names, String[] v, String def) {
        ListPreference p = new ListPreference(this);
        p.setKey(k); p.setTitle(t); p.setDialogTitle(t); p.setEntries(names); p.setEntryValues(v); p.setDefaultValue(def);
        cat.addPreference(p);
        if (p.getEntry() == null) p.setValue(def); // repairs a value this list does not offer
        summary(p);
    }
    private void summary(ListPreference p) { p.setSummary(String.valueOf(p.getEntry()).replace("%", "%%")); }
    private void action(String t, String sum, Runnable r) {
        Preference p = new Preference(this);
        p.setTitle(t); p.setSummary(sum);
        p.setOnPreferenceClickListener(x -> { r.run(); return true; });
        cat.addPreference(p);
    }
    @Override protected void onResume() { super.onResume(); Prefs.sp(this).registerOnSharedPreferenceChangeListener(this); }
    @Override protected void onPause() { super.onPause(); Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(this); }
    @Override public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        Preference p = key == null ? null : findPreference(key);
        if (p instanceof ListPreference) summary((ListPreference) p);
        if ("drawing".equals(key)) sp.edit().remove("gpu_tries").commit(); // a fresh chance for the driver
        Gecko.applySettings(this);
    }

    private void restart() { new Handler().postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 300); }
    private void warn(String m, Runnable go) { new AlertDialog.Builder(this).setTitle("Change system files?").setMessage(m).setPositiveButton("Continue", (d, w) -> go.run()).setNegativeButton(android.R.string.cancel, null).show(); }
    private void rootDone(boolean ok, String m) { new AlertDialog.Builder(this).setTitle(ok ? "Done" : "Didn't work").setMessage(m).setPositiveButton(android.R.string.ok, null).show(); }

    private void clear() {
        String[] n = {"Browsing history", "Cookies and site data", "Cache", "Site permissions"};
        boolean[] on = {true, true, true, false};
        new AlertDialog.Builder(this).setTitle("Clear browsing data").setMultiChoiceItems(n, on, (d, i, c) -> on[i] = c).setPositiveButton("Clear", (d, w) -> {
            if (on[0]) Store.get(this).clear("history");
            long f = (on[1] ? StorageController.ClearFlags.COOKIES | StorageController.ClearFlags.DOM_STORAGES | StorageController.ClearFlags.AUTH_SESSIONS : 0)
                    | (on[2] ? StorageController.ClearFlags.ALL_CACHES : 0) | (on[3] ? StorageController.ClearFlags.PERMISSIONS : 0);
            if (f == 0 || Gecko.runtime == null) Ui.toast(this, "Cleared");
            else Gecko.runtime.getStorageController().clearData(f).accept(v -> Ui.toast(this, "Cleared"), e -> Ui.toast(this, "Some data couldn't be cleared"));
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private String caDate() {
        File u = new File(getFilesDir(), "cacert.pem");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(u.exists() ? new FileInputStream(u) : getAssets().open("cacert.pem"), "US-ASCII"))) {
            for (String l; (l = r.readLine()) != null && l.startsWith("#");) { int i = l.indexOf("as of: "); if (i >= 0) return "Mozilla's list from " + l.substring(i + 7); }
        } catch (IOException e) { return null; }
        return "Bundled list";
    }
    /** Downloaded over a connection the current roots already verify, then sanity-checked before use. */
    private void updateCerts() {
        fetch(CA_URL, new File(getFilesDir(), "cacert.tmp"), f -> {
            int n = 0;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "US-ASCII"))) { for (String l; (l = r.readLine()) != null;) if (l.startsWith("-----END CERT")) n++; } catch (IOException e) { n = 0; }
            boolean ok = n > 80 && f.renameTo(new File(getFilesDir(), "cacert.pem"));
            final int count = n;
            post(() -> Ui.toast(this, ok ? count + " roots installed. Restart the engine to use them." : "The downloaded list looked wrong; keeping the current one"));
        });
    }
    private void hosts() { fetch(HOSTS_URL, new File(getFilesDir(), "hosts.txt"), f -> { if (f.length() > 100000) Root.installHosts(this, f, this::rootDone); else post(() -> Ui.toast(this, "Download was incomplete")); }); }
    interface Got { void on(File f); }
    /** Fetches with Gecko (modern TLS on any Android) and calls back on a worker thread. */
    private void fetch(String url, File to, Got g) {
        if (Gecko.runtime == null) return;
        Ui.toast(this, "Downloading\u2026");
        new GeckoWebExecutor(Gecko.runtime).fetch(new WebRequest(url)).accept(r -> new Thread("fetch") {
            @Override public void run() {
                try {
                    if (r.statusCode != 200 || r.body == null) throw new IOException("HTTP " + r.statusCode);
                    try (InputStream in = r.body; OutputStream o = new FileOutputStream(to)) { byte[] b = new byte[16384]; for (int n; (n = in.read(b)) >= 0;) o.write(b, 0, n); }
                    g.on(to);
                } catch (IOException e) { post(() -> Ui.toast(SettingsActivity.this, "Download failed: " + e.getMessage())); }
            }
        }.start(), e -> Ui.toast(this, "Download failed"));
    }
}
