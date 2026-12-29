package com.cidstech.firekat.ui;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.util.SparseArray;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import com.cidstech.firekat.R;
import java.io.*;
import java.util.*;
import org.json.*;
import org.mozilla.geckoview.*;

/** The browser window, laid out like Chrome for Android in 2012: light toolbar on phones, dark tab strip on tablets. */
@SuppressWarnings("deprecation")
public class BrowserActivity extends Activity implements Root.BrowserLike {
    interface Result { void on(Intent data); }
    interface Granted { void on(boolean ok); }

    final ArrayList<Tab> tabs = new ArrayList<>();
    Tab current;
    private final ArrayList<Tab> closed = new ArrayList<>();
    private boolean tablet, dark, fullscreen;
    private LinearLayout root, toolbar, findBar;
    private TabStrip strip;
    private AutoCompleteTextView omni;
    private ImageButton back, forward, reload, star, menu;
    private ImageView siteIcon;
    private TextView tabCount;
    private View progress;
    private FrameLayout stage;
    private GeckoView gecko;
    private NtpView ntp;
    private TabSwitcher switcher;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SparseArray<Object> pending = new SparseArray<>();
    private int nextRequest = 100;

    // ---- lifecycle ----

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(null); // tabs are restored from our own session file
        Gecko.window = this;
        tablet = Ui.tablet(this);
        build();
        if (Prefs.on(this, "awake", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try { Gecko.start(this); }
        catch (Throwable t) { android.util.Log.e("FireKat", "engine start", t); fatal(t); return; }
        restore();
        if (!handleIntent(getIntent()) && tabs.isEmpty()) newTab(false);
        if (current == null) select(tabs.get(tabs.size() - 1));
    }
    private void fatal(Throwable t) {
        TextView v = new TextView(this);
        v.setText("Kit couldn't start the engine on this device.\n\n" + android.util.Log.getStackTraceString(t));
        v.setPadding(30, 30, 30, 30);
        ScrollView s = new ScrollView(this);
        s.addView(v);
        setContentView(s);
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handleIntent(i); }
    private boolean handleIntent(Intent i) {
        String a = i == null ? null : i.getAction(), url = null;
        if (Intent.ACTION_VIEW.equals(a)) url = i.getDataString();
        else if (Intent.ACTION_WEB_SEARCH.equals(a)) url = i.getStringExtra(SearchManager.QUERY);
        else if (Intent.ACTION_SEND.equals(a)) url = i.getStringExtra(Intent.EXTRA_TEXT);
        if (url == null) return false;
        url = Prefs.toUrl(this, url);
        // Other apps may only open web pages, never local files or privileged pages.
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false;
        openTab(url, false, true);
        return true;
    }
    @Override protected void onResume() {
        super.onResume();
        Gecko.window = this;
        if (current != null && current.session != null) current.session.setActive(true);
        if (ntp != null) ntp.refresh();
        changed(current);
    }
    @Override protected void onPause() { super.onPause(); save(); }
    @Override protected void onStop() {
        super.onStop();
        if (current != null && current.session != null && !Prefs.on(this, "bg_media", true)) current.session.setActive(false);
    }
    @Override protected void onDestroy() {
        if (Gecko.window == this) Gecko.window = null;
        if (gecko != null && gecko.getSession() != null) gecko.releaseSession();
        for (Tab t : tabs) t.discard();
        super.onDestroy();
    }
    @Override public void onLowMemory() { super.onLowMemory(); trim(1); }
    @Override public void onTrimMemory(int level) { super.onTrimMemory(level); if (level >= 10 && level != 20) trim(1); }
    @Override public Context context() { return this; }
    @Override public void post(Runnable r) { runOnUiThread(r); }

    // ---- layout ----

    private int barHeight() { return Ui.dp(this, tablet ? 56 : 52); }

    private void build() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF1B1B1B);
        if (tablet) root.addView(strip = new TabStrip(this), new LinearLayout.LayoutParams(-1, Ui.dp(this, 42)));

        toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        back = Ui.button(this, Ic.BACK, Ui.INK, "Back", v -> back());
        back.setOnLongClickListener(v -> { showTabHistory(); return true; });
        forward = Ui.button(this, Ic.FORWARD, Ui.INK, "Forward", v -> { if (current.session != null) current.session.goForward(); });
        reload = Ui.button(this, Ic.RELOAD, Ui.INK, "Reload", v -> reloadOrStop());
        star = Ui.button(this, Ic.STAR, Ui.INK, "Bookmark", v -> toggleBookmark());
        int w = Ui.dp(this, 48);
        if (tablet) {
            for (View b : new View[] {back, forward, reload}) toolbar.addView(b, w, -1);
            toolbar.addView(Ui.button(this, Ic.HOME, Ui.INK, "Home", v -> home()), w, -1);
        }
        LinearLayout box = new LinearLayout(this);
        box.setId(R.id.omnibox);
        box.setGravity(Gravity.CENTER_VERTICAL);
        siteIcon = new ImageView(this);
        siteIcon.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 4), 0);
        siteIcon.setOnClickListener(v -> showSiteInfo());
        siteIcon.setContentDescription("Site information");
        box.addView(siteIcon, Ui.dp(this, 34), -1);
        omni = new AutoCompleteTextView(this);
        omni.setBackgroundDrawable(null);
        omni.setSingleLine();
        omni.setTextSize(17);
        omni.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 6), 0);
        omni.setHint("Search or type URL");
        omni.setSelectAllOnFocus(true);
        omni.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        omni.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        omni.setThreshold(1);
        omni.setDropDownAnchor(R.id.omnibox);
        Suggest suggest = new Suggest(this);
        omni.setAdapter(suggest);
        omni.setOnItemClickListener((p, v, i, id) -> go(suggest.getItem(i).url));
        omni.setOnEditorActionListener((v, act, ev) -> {
            if (ev != null && ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            go(omni.getText().toString());
            return true;
        });
        omni.setOnFocusChangeListener((v, f) -> { if (!f) { omni.dismissDropDown(); showUrl(); } else omni.setText(current.isNtp() ? "" : current.url); });
        box.addView(omni, new LinearLayout.LayoutParams(0, -1, 1));
        if (tablet) box.addView(star, Ui.dp(this, 40), -1);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, Ui.dp(this, 38), 1);
        bp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 4), 0);
        toolbar.addView(box, bp);
        if (!tablet) {
            tabCount = new TextView(this);
            tabCount.setGravity(Gravity.CENTER);
            tabCount.setTextSize(13);
            tabCount.setTypeface(Typeface.DEFAULT_BOLD);
            tabCount.setContentDescription("Tabs");
            FrameLayout f = new FrameLayout(this);
            f.addView(tabCount, new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 22), Gravity.CENTER));
            f.setBackgroundDrawable(Ui.press(null));
            f.setOnClickListener(v -> showSwitcher());
            f.setOnLongClickListener(v -> { newTab(current.incognito); return true; });
            toolbar.addView(f, Ui.dp(this, 46), -1);
        }
        menu = Ui.button(this, Ic.MENU, Ui.INK, "Menu", v -> showMenu());
        toolbar.addView(menu, Ui.dp(this, 40), -1);
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, barHeight()));

        stage = new FrameLayout(this);
        stage.setFocusableInTouchMode(true); // takes initial focus so the keyboard stays down
        gecko = new GeckoView(this);
        stage.addView(gecko, -1, -1);
        progress = new View(this);
        progress.setBackgroundColor(Ui.BLUE);
        stage.addView(progress, new FrameLayout.LayoutParams(0, Ui.dp(this, 3), Gravity.TOP));
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        stage.requestFocus();
    }

    /** Light chrome for normal tabs; the charcoal look for incognito and night mode. */
    private void paint() {
        dark = current != null && current.incognito || Prefs.on(this, "night", false);
        int ink = dark ? 0xFFDDDDDD : Ui.INK;
        toolbar.setBackgroundDrawable(dark ? Ui.vertical(0xFF45494E, 0xFF33363A) : Ui.vertical(0xFFF6F6F6, 0xFFDCDCDC));
        View box = findViewById(R.id.omnibox);
        box.setBackgroundDrawable(Ui.box(dark ? 0xFF26282B : Color.WHITE, dark ? 0xFF17181A : 0xFFB5B5B5, Ui.dp(this, 2), Math.max(1, Ui.dp(this, 1))));
        omni.setTextColor(dark ? 0xFFEEEEEE : 0xFF333333);
        omni.setHintTextColor(0xFF999999);
        for (ImageButton b : new ImageButton[] {back, forward, reload, star, menu}) if (b.getDrawable() != null) b.getDrawable().setColorFilter(ink, PorterDuff.Mode.SRC_IN);
        if (tabCount != null) {
            tabCount.setTextColor(ink);
            tabCount.setBackgroundDrawable(Ui.box(Color.TRANSPARENT, ink, Ui.dp(this, 2), Ui.dp(this, 2)));
        }
    }

    // ---- tabs ----

    void newTab(boolean incognito) {
        Tab t = new Tab(this, incognito);
        tabs.add(current == null ? tabs.size() : tabs.indexOf(current) + 1, t);
        select(t);
        String home = Prefs.home(this);
        if (!incognito && home.length() > 0) t.load(Prefs.toUrl(this, home));
        changed(t);
    }
    void openTab(String url, boolean incognito, boolean focus) {
        Tab t = new Tab(this, incognito);
        t.url = url;
        tabs.add(current == null ? tabs.size() : tabs.indexOf(current) + 1, t);
        if (focus) select(t); else { t.open(); t.session.setActive(false); Ui.toast(this, "Opened in background"); changed(t); }
    }
    /** Gecko opens the returned session itself, so it must not be opened here. */
    GeckoSession newTabForGecko(boolean incognito, boolean focus) {
        Tab t = new Tab(this, incognito);
        GeckoSession s = t.create();
        t.url = "about:blank#";
        tabs.add(current == null ? tabs.size() : tabs.indexOf(current) + 1, t);
        if (focus) ui.post(() -> { if (tabs.contains(t)) select(t); });
        return s;
    }

    void select(Tab t) {
        hideSwitcher();
        closeFind();
        if (current != null && current != t && current.session != null) {
            current.session.setActive(false);
            Gecko.runtime.getWebExtensionController().setTabActive(current.session, false);
        }
        current = t;
        t.lastUsed = SystemClock.uptimeMillis();
        showContent();
        trim(Gecko.lowMemory(this) ? 2 : 8);
        paint();
        changed(t);
    }

    /** Shows the native new tab page or attaches the tab's Gecko session to the view. */
    private void showContent() {
        if (current.isNtp()) {
            if (gecko.getSession() != null) gecko.releaseSession();
            gecko.setVisibility(View.INVISIBLE);
            if (ntp != null) stage.removeView(ntp);
            stage.addView(ntp = new NtpView(this, current.incognito), 1);
            return;
        }
        if (ntp != null) { stage.removeView(ntp); ntp = null; }
        gecko.setVisibility(View.VISIBLE);
        GeckoSession s = current.open();
        if (gecko.getSession() != s) {
            if (gecko.getSession() != null) gecko.releaseSession();
            gecko.coverUntilFirstPaint(dark ? 0xFF1B1B1B : Color.WHITE);
            gecko.setSession(s);
        }
        s.setActive(true);
        Gecko.runtime.getWebExtensionController().setTabActive(s, true);
    }

    /** Keeps at most n live pages, dropping the least recently used ones. */
    private void trim(int n) {
        ArrayList<Tab> live = new ArrayList<>();
        for (Tab t : tabs) if (t.session != null && t.session.isOpen() && t != current) live.add(t);
        Collections.sort(live, (a, b) -> a.lastUsed < b.lastUsed ? -1 : a.lastUsed > b.lastUsed ? 1 : 0);
        for (int i = 0; i < live.size() - (n - 1); i++) if (!live.get(i).incognito || n > 1) live.get(i).discard();
    }

    void closeTab(Tab t) {
        int i = tabs.indexOf(t);
        if (i < 0) return;
        tabs.remove(i);
        if (t == current && gecko.getSession() != null) gecko.releaseSession();
        t.discard();
        if (!t.incognito && !t.isNtp()) { closed.add(0, t); if (closed.size() > 20) closed.remove(20); }
        if (t == current) {
            current = null;
            if (tabs.isEmpty()) newTab(false);
            else if (switcher == null) select(tabs.get(Math.min(i, tabs.size() - 1)));
            else current = tabs.get(Math.min(i, tabs.size() - 1));
        }
        changed(current);
        saveSoon();
    }
    List<Tab> recentlyClosed() { return closed; }
    void reopen(Tab t) { closed.remove(t); tabs.add(t); select(t); }
    void sessionLost(Tab t) { if (t == current) ui.post(() -> { if (t == current && gecko.getSession() != null) gecko.releaseSession(); crashedPage(t); }); }
    private void crashedPage(Tab t) {
        new AlertDialog.Builder(this).setIcon(R.drawable.kit_sit).setTitle("Kit dropped this page").setMessage("The page used too much memory or crashed.")
                .setPositiveButton("Reload", (d, w) -> { if (t == current) showContent(); }).setNegativeButton("Close tab", (d, w) -> closeTab(t)).show();
    }

    /** A tab's state changed; refresh whatever shows it. */
    void changed(Tab t) {
        if (strip != null) strip.update();
        if (tabCount != null) tabCount.setText(tabs.size() > 99 ? ":)" : "" + tabs.size());
        if (t == null || t != current) return;
        if (ntp != null && !t.isNtp()) showContent();
        back.setEnabled(t.canBack); forward.setEnabled(t.canForward);
        back.getDrawable().setAlpha(t.canBack ? 255 : 80); forward.getDrawable().setAlpha(t.canForward ? 255 : 80);
        icon(reload, t.loading ? Ic.STOP : Ic.RELOAD);
        icon(star, !t.isNtp() && Store.get(this).bookmarked(t.url) ? Ic.STAR_ON : Ic.STAR);
        siteIcon.setImageDrawable(new Ic(this, t.secure ? Ic.LOCK : t.isNtp() ? Ic.SEARCH : Ic.GLOBE, t.secure ? 0xFF669900 : 0xFF999999, 20));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) progress.getLayoutParams();
        lp.width = t.loading ? stage.getWidth() * Math.max(5, t.progress) / 100 : 0;
        progress.setLayoutParams(lp);
        if (!omni.hasFocus()) showUrl();
    }
    private void icon(ImageButton b, String def) {
        if (def.equals(b.getTag())) return;
        b.setTag(def);
        b.setImageDrawable(new Ic(this, def, dark ? 0xFFDDDDDD : def == Ic.STAR_ON ? Ui.BLUE : Ui.INK, 28));
    }
    /** Host in full strength, the rest greyed out, as Chrome did. */
    private void showUrl() {
        if (current == null) return;
        String u = current.isNtp() ? "" : current.url;
        SpannableString s = new SpannableString(u.startsWith("http://") ? u.substring(7) : u);
        String host = Uri.parse(u).getHost();
        int at = host == null ? -1 : s.toString().indexOf(host);
        if (at >= 0) {
            int grey = dark ? 0xFF999999 : 0xFF9A9A9A;
            s.setSpan(new android.text.style.ForegroundColorSpan(grey), 0, at, 0);
            s.setSpan(new android.text.style.ForegroundColorSpan(grey), at + host.length(), s.length(), 0);
            if (current.secure && u.startsWith("https")) s.setSpan(new android.text.style.ForegroundColorSpan(0xFF669900), 0, 5, 0);
        }
        omni.setText(s, TextView.BufferType.SPANNABLE);
        omni.dismissDropDown();
    }

    // ---- navigation ----

    void go(String text) {
        if (text.trim().length() == 0) return;
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(omni.getWindowToken(), 0);
        String url = Prefs.toUrl(this, text);
        current.load(url);
        stage.requestFocus();
        showContent();
        changed(current);
    }
    private void home() { String h = Prefs.home(this); if (h.length() > 0) go(h); else newTab(current.incognito); }
    private void back() { if (current.session != null && current.canBack) current.session.goBack(); }
    private void reloadOrStop() {
        if (current.session == null) { if (!current.isNtp()) showContent(); return; }
        if (current.loading) current.session.stop(); else current.session.reload();
    }
    private void toggleBookmark() {
        if (current.isNtp()) return;
        Store s = Store.get(this);
        boolean had = s.bookmarked(current.url);
        if (had) s.remove("bookmarks", current.url); else s.add("bookmarks", current.url, current.label());
        Ui.toast(this, had ? "Bookmark removed" : "Bookmark added");
        changed(current);
    }
    @Override public void onBackPressed() {
        if (fullscreen) { if (current.session != null) current.session.exitFullScreen(); setFullscreen(false); }
        else if (switcher != null) select(current);
        else if (findBar != null) closeFind();
        else if (omni.hasFocus()) stage.requestFocus();
        else if (current != null && current.canBack) back();
        else if (tabs.size() > 1 && current != null) closeTab(current);
        else moveTaskToBack(true);
    }
    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU && e.getRepeatCount() == 0) { showMenu(); return true; }
        if (code == KeyEvent.KEYCODE_SEARCH) { omni.requestFocus(); return true; }
        if (e.isCtrlPressed()) {
            switch (code) {
                case KeyEvent.KEYCODE_T: newTab(false); return true;
                case KeyEvent.KEYCODE_W: closeTab(current); return true;
                case KeyEvent.KEYCODE_L: omni.requestFocus(); return true;
                case KeyEvent.KEYCODE_R: reloadOrStop(); return true;
                case KeyEvent.KEYCODE_F: find(); return true;
                case KeyEvent.KEYCODE_TAB: select(tabs.get((tabs.indexOf(current) + 1) % tabs.size())); return true;
            }
        }
        return super.onKeyDown(code, e);
    }

    /** Hands non-web links to other apps. Returns true if the page should not load the address itself. */
    boolean handleExternal(String uri, boolean gesture) {
        String scheme = Uri.parse(uri).getScheme();
        if (scheme == null || Arrays.asList("http", "https", "about", "data", "blob", "resource", "moz-extension", "javascript", "view-source", "file", "ws", "wss", "chrome").contains(scheme.toLowerCase(Locale.US))) return false;
        if (!gesture) return true;
        try {
            Intent i = "intent".equalsIgnoreCase(scheme) ? Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            // A page must not be able to aim at a private component or pass along file grants.
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            i.setComponent(null);
            if (Build.VERSION.SDK_INT >= 15) i.setSelector(null);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            String fallback = i.getStringExtra("browser_fallback_url");
            boolean can = getPackageManager().resolveActivity(i, 0) != null;
            if (!can && fallback != null && fallback.startsWith("http")) { ui.post(() -> go(fallback)); return true; }
            if (!can) { Ui.toast(this, "No app can open this link"); return true; }
            new AlertDialog.Builder(this).setMessage("Open this link in another app?\n\n" + uri).setPositiveButton("Open", (d, w) -> {
                try { startActivity(i); } catch (Exception e) { Ui.toast(this, "Couldn't open the app"); }
            }).setNegativeButton(android.R.string.cancel, null).show();
        } catch (java.net.URISyntaxException e) { Ui.toast(this, "Bad link"); }
        return true;
    }

    void setFullscreen(boolean on) {
        fullscreen = on;
        toolbar.setVisibility(on ? View.GONE : View.VISIBLE);
        if (strip != null) strip.setVisibility(on ? View.GONE : View.VISIBLE);
        Ui.immersive(this, on);
    }

    // ---- tab switcher ----

    void showSwitcher() {
        if (switcher != null) { select(current); return; }
        stage.requestFocus();
        if (!current.isNtp() && current.session != null && gecko.getSession() == current.session) {
            Tab t = current;
            try {
                gecko.capturePixels().accept(b -> { if (b != null) { t.thumb = scale(b); if (switcher != null) switcher.invalidateCards(); } }, e -> { });
            } catch (IllegalStateException compositorNotReady) { }
        }
        switcher = new TabSwitcher(this);
        root.addView(switcher, new LinearLayout.LayoutParams(-1, -1));
        toolbar.setVisibility(View.GONE);
        stage.setVisibility(View.GONE);
    }
    private Bitmap scale(Bitmap b) {
        int w = Math.min(b.getWidth(), Ui.dp(this, 260));
        Bitmap out = Bitmap.createScaledBitmap(b, w, Math.max(1, b.getHeight() * w / b.getWidth()), true);
        if (out != b) b.recycle();
        return out;
    }
    private void hideSwitcher() {
        if (switcher == null) return;
        root.removeView(switcher);
        switcher = null;
        stage.setVisibility(View.VISIBLE);
        stage.requestFocus(); // before the toolbar returns, or the omnibox would take focus
        toolbar.setVisibility(View.VISIBLE);
    }

    // ---- menus ----

    /** Prefixes marking a menu row as a checkbox; drawn as icons since old fonts lack box glyphs. */
    private static final String ON = "\u0001", OFF = "\u0002";

    private void showMenu() {
        final ArrayList<String> names = new ArrayList<>();
        final ArrayList<Runnable> acts = new ArrayList<>();
        boolean page = !current.isNtp();
        add(names, acts, "New tab", () -> newTab(false));
        add(names, acts, "New incognito tab", () -> newTab(true));
        add(names, acts, "Bookmarks", () -> library("bookmarks"));
        add(names, acts, "History", () -> library("history"));
        add(names, acts, "Downloads", () -> library("downloads"));
        for (WebExtension e : Gecko.extensions.values()) {
            if (!e.metaData.enabled) continue;
            WebExtension.Action a = Gecko.action(e, current);
            if (a == null || Boolean.FALSE.equals(a.enabled)) continue;
            String badge = a.badgeText == null || a.badgeText.length() == 0 ? "" : "  (" + a.badgeText + ")";
            add(names, acts, (e.metaData.name == null ? e.id : e.metaData.name) + badge, a::click);
        }
        if (page) {
            add(names, acts, "Share\u2026", () -> share(current.label(), current.url));
            add(names, acts, "Find in page", this::find);
            add(names, acts, (current.desktop ? ON : OFF) + "Request desktop site", () -> current.setDesktop(!current.desktop));
            add(names, acts, "Add to home screen", this::addShortcut);
            add(names, acts, "Save as PDF", this::savePdf);
            add(names, acts, "View source", () -> openTab("view-source:" + current.url, current.incognito, true));
        }
        add(names, acts, (Prefs.on(this, "night", false) ? ON : OFF) + "Night mode", () -> {
            Prefs.sp(this).edit().putBoolean("night", !Prefs.on(this, "night", false)).commit();
            Gecko.applySettings(this); paint(); changed(current);
        });
        add(names, acts, "Add-ons", () -> startActivity(new Intent(this, AddonsActivity.class)));
        add(names, acts, "Settings", () -> startActivity(new Intent(this, SettingsActivity.class)));
        add(names, acts, "About FireKat", () -> startActivity(new Intent(this, AboutActivity.class)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundDrawable(Ui.box(0xFFF5F5F5, 0xFFAAAAAA, 0, Math.max(1, Ui.dp(this, 1))));
        PopupWindow pop = new PopupWindow(col, Ui.dp(this, 250), -2, true);
        if (!tablet) { // phones keep navigation in the menu's top row
            LinearLayout row = new LinearLayout(this);
            Object[][] items = {{Ic.BACK, "Back", (Runnable) this::back, current.canBack}, {Ic.FORWARD, "Forward", (Runnable) () -> current.session.goForward(), current.canForward},
                    {Store.get(this).bookmarked(current.url) ? Ic.STAR_ON : Ic.STAR, "Bookmark", (Runnable) this::toggleBookmark, page},
                    {current.loading ? Ic.STOP : Ic.RELOAD, "Reload", (Runnable) this::reloadOrStop, page}};
            for (Object[] it : items) {
                boolean on = (Boolean) it[3];
                ImageButton b = Ui.button(this, (String) it[0], on ? Ui.INK : 0xFFCCCCCC, (String) it[1], v -> { pop.dismiss(); ((Runnable) it[2]).run(); });
                b.setEnabled(on);
                row.addView(b, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
            }
            col.addView(row);
            View line = new View(this);
            line.setBackgroundColor(Ui.BLUE);
            col.addView(line, -1, Ui.dp(this, 2));
        }
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, names) {
            @Override public View getView(int i, View v, ViewGroup p) {
                TextView t = (TextView) super.getView(i, v, p);
                t.setTextColor(0xFF333333); t.setTextSize(17); t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END);
                String n = names.get(i);
                boolean on = n.startsWith(ON), box = on || n.startsWith(OFF);
                if (box) t.setText(n.substring(1));
                t.setCompoundDrawablesWithIntrinsicBounds(null, null, box ? new Ic(BrowserActivity.this, on ? Ic.BOX_ON : Ic.BOX, on ? Ui.BLUE : 0xFF888888, 24) : null, null);
                return t;
            }
        });
        list.setOnItemClickListener((p, v, i, id) -> { pop.dismiss(); acts.get(i).run(); });
        col.addView(list, -1, -2);
        pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pop.setOutsideTouchable(true);
        int[] at = new int[2];
        toolbar.getLocationInWindow(at);
        pop.setHeight(Math.min(root.getHeight() - at[1] - Ui.dp(this, 8), Ui.dp(this, 48) * names.size() + Ui.dp(this, 54)));
        pop.showAtLocation(root, Gravity.TOP | Gravity.RIGHT, Ui.dp(this, 4), at[1] + Ui.dp(this, 4));
    }
    private static void add(List<String> n, List<Runnable> a, String name, Runnable r) { n.add(name); a.add(r); }
    void library(String which) { startForResult(new Intent(this, LibraryActivity.class).putExtra("table", which), d -> { if (d != null && d.getDataString() != null) { if (d.getBooleanExtra("new", false)) openTab(d.getDataString(), false, true); else go(d.getDataString()); } }); }

    private void showTabHistory() {
        GeckoSession.SessionState st = current.state;
        if (st == null || st.isEmpty()) return;
        String[] names = new String[st.size()];
        for (int i = 0; i < names.length; i++) names[i] = st.get(i).getTitle();
        new AlertDialog.Builder(this).setTitle("Tab history").setSingleChoiceItems(names, st.getCurrentIndex(), (d, i) -> { d.dismiss(); if (current.session != null) current.session.gotoHistoryIndex(i); }).show();
    }

    void showContextMenu(Tab t, GeckoSession.ContentDelegate.ContextElement e) {
        final ArrayList<String> n = new ArrayList<>();
        final ArrayList<Runnable> a = new ArrayList<>();
        String link = e.linkUri, src = e.srcUri;
        if (link != null) {
            add(n, a, "Open in new tab", () -> openTab(link, t.incognito, false));
            add(n, a, "Open in incognito tab", () -> openTab(link, true, true));
            add(n, a, "Copy link address", () -> copy(link));
            add(n, a, "Share link\u2026", () -> share("", link));
            add(n, a, "Save link", () -> fetchToDownloads(link, t));
        }
        if (src != null && e.type != GeckoSession.ContentDelegate.ContextElement.TYPE_NONE) {
            boolean img = e.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE;
            add(n, a, img ? "Save image" : "Save media", () -> fetchToDownloads(src, t));
            add(n, a, img ? "Open image in new tab" : "Open media in new tab", () -> openTab(src, t.incognito, true));
            add(n, a, "Copy media address", () -> copy(src));
        }
        if (n.isEmpty()) return;
        new AlertDialog.Builder(this).setTitle(link != null ? link : src).setItems(n.toArray(new String[0]), (d, i) -> a.get(i).run()).show();
    }
    private void fetchToDownloads(String url, Tab t) {
        new GeckoWebExecutor(Gecko.runtime).fetch(new WebRequest.Builder(url).referrer(t.url).build(), t.incognito ? GeckoWebExecutor.FETCH_FLAGS_PRIVATE : 0)
                .accept(r -> Downloads.confirm(this, r), e -> Ui.toast(this, "Couldn't download that"));
    }
    private void copy(String s) { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("link", s)); Ui.toast(this, "Copied"); }
    void share(String subject, String text) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text), "Share via")); }

    private void addShortcut() {
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(current.url)).setClassName(this, "com.cidstech.firekat.boot.SetupActivity");
        String name = current.label();
        if (Build.VERSION.SDK_INT >= 26) {
            android.content.pm.ShortcutManager m = getSystemService(android.content.pm.ShortcutManager.class);
            m.requestPinShortcut(new android.content.pm.ShortcutInfo.Builder(this, current.url).setShortLabel(name).setIcon(Icon.createWithResource(this, R.drawable.ic_launcher)).setIntent(open).build(), null);
        } else {
            sendBroadcast(new Intent("com.android.launcher.action.INSTALL_SHORTCUT").putExtra(Intent.EXTRA_SHORTCUT_INTENT, open).putExtra(Intent.EXTRA_SHORTCUT_NAME, name)
                    .putExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE, Intent.ShortcutIconResource.fromContext(this, R.drawable.ic_launcher)));
            Ui.toast(this, "Added to home screen");
        }
    }
    private void savePdf() {
        String url = current.url, name = current.label().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_") + ".pdf";
        withPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE, ok -> {
            if (ok && current.session != null) current.session.saveAsPdf().accept(in -> Downloads.save(this, in, url, name, "application/pdf"), e -> Ui.toast(this, "Couldn't make a PDF of this page"));
        });
    }

    private void showSiteInfo() {
        if (current.isNtp()) { omni.requestFocus(); return; }
        GeckoSession.ProgressDelegate.SecurityInformation s = current.security;
        StringBuilder m = new StringBuilder(current.url).append("\n\n");
        if (current.secure && s != null) {
            m.append(current.exception ? "Encrypted, but you accepted an unverified certificate." : "The connection is encrypted and the site's certificate is valid.");
            if (s.certificate != null) m.append("\n\nIssued by: ").append(s.certificate.getIssuerX500Principal().getName()).append("\nExpires: ").append(android.text.format.DateFormat.getDateFormat(this).format(s.certificate.getNotAfter()));
        } else m.append("The connection is not encrypted. Don't enter passwords here.");
        new AlertDialog.Builder(this).setIcon(new Ic(this, current.secure ? Ic.LOCK : Ic.GLOBE, current.secure ? 0xFF669900 : 0xFFCC0000)).setTitle(Ui.host(current.url)).setMessage(m)
                .setPositiveButton(android.R.string.ok, null).setNeutralButton("Clear site data", (d, w) -> Gecko.runtime.getStorageController().clearDataFromHost(Uri.parse(current.url).getHost(), StorageController.ClearFlags.ALL)
                        .accept(v -> Ui.toast(this, "Site data cleared"))).show();
    }

    // ---- find in page ----

    private void find() {
        if (findBar != null || current.session == null) return;
        findBar = new LinearLayout(this);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setBackgroundDrawable(Ui.vertical(0xFFF6F6F6, 0xFFDCDCDC));
        EditText q = new EditText(this);
        q.setHint("Find in page"); q.setSingleLine(); q.setTextColor(0xFF333333); q.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        TextView count = new TextView(this);
        count.setTextColor(0xFF888888); count.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        SessionFinder f = current.session.getFinder();
        f.setDisplayFlags(GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL);
        GeckoResult.Consumer<GeckoSession.FinderResult> show = r -> count.setText(r == null ? "" : r.found ? r.current + "/" + r.total : "0/0");
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { if (s.length() == 0) { f.clear(); count.setText(""); } else f.find(s.toString(), 0).accept(show); }
        });
        q.setOnEditorActionListener((v, a, e) -> { f.find(null, 0).accept(show); return true; });
        findBar.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
        findBar.addView(count);
        findBar.addView(Ui.button(this, Ic.UP, Ui.INK, "Previous", v -> f.find(null, GeckoSession.FINDER_FIND_BACKWARDS).accept(show)), Ui.dp(this, 46), barHeight());
        findBar.addView(Ui.button(this, Ic.DOWN, Ui.INK, "Next", v -> f.find(null, 0).accept(show)), Ui.dp(this, 46), barHeight());
        findBar.addView(Ui.button(this, Ic.STOP, Ui.INK, "Close", v -> closeFind()), Ui.dp(this, 46), barHeight());
        root.addView(findBar, root.indexOfChild(toolbar) + 1, new LinearLayout.LayoutParams(-1, barHeight()));
        q.requestFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(q, 0);
    }
    private void closeFind() {
        if (findBar == null) return;
        if (current != null && current.session != null) current.session.getFinder().clear();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(findBar.getWindowToken(), 0);
        root.removeView(findBar);
        findBar = null;
    }

    // ---- extensions ----

    GeckoSession showExtensionPopup(WebExtension ext) {
        GeckoSession s = new GeckoSession(new GeckoSessionSettings.Builder().build());
        Dialog d = new Dialog(this, android.R.style.Theme_Holo_Light_Dialog);
        d.setTitle(ext.metaData.name);
        s.setPromptDelegate(new Prompts(this));
        s.setContentDelegate(new GeckoSession.ContentDelegate() { @Override public void onCloseRequest(GeckoSession x) { d.dismiss(); } });
        s.setNavigationDelegate(new Compat.Nav() {
            @Override void location(GeckoSession x, String u) { }
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession x, String uri) { d.dismiss(); return GeckoResult.fromValue(newTabForGecko(false, true)); }
        });
        s.open(Gecko.runtime); // unlike tabs, popup sessions are opened by the app; Gecko then loads the popup page
        ui.post(() -> {
            GeckoView v = new GeckoView(this);
            v.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW); // a SurfaceView would sit under the dialog's dimming on Android 5
            v.setSession(s);
            d.setContentView(v, new ViewGroup.LayoutParams(Math.min(root.getWidth() - Ui.dp(this, 24), Ui.dp(this, 420)), Math.min(root.getHeight() - Ui.dp(this, 90), Ui.dp(this, 560))));
            d.setOnDismissListener(x -> { v.releaseSession(); if (s.isOpen()) s.close(); });
            d.show();
            d.getWindow().setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        });
        return s;
    }
    void askInstall(WebExtension ext, String[] perms, GeckoResult<Boolean> answer) {
        String p = perms == null || perms.length == 0 ? "No special permissions." : "It can use: " + TextUtils.join(", ", perms);
        Activity top = AddonsActivity.visible != null ? AddonsActivity.visible : this;
        new AlertDialog.Builder(top).setIcon(R.drawable.kit_peek).setTitle("Add " + ext.metaData.name + "?").setMessage(p)
                .setPositiveButton("Add", (d, w) -> answer.complete(true)).setNegativeButton(android.R.string.cancel, (d, w) -> answer.complete(false)).setOnCancelListener(d -> answer.complete(false)).show();
    }

    // ---- results and permissions ----

    void startForResult(Intent i, Result r) {
        int code = nextRequest++;
        pending.put(code, r);
        try { startActivityForResult(i, code); } catch (ActivityNotFoundException e) { pending.remove(code); r.on(null); }
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        Object r = pending.get(code);
        pending.remove(code);
        if (r instanceof Result) ((Result) r).on(result == RESULT_OK ? data : null);
    }
    void withPermission(String p, Granted g) { withPermissions(new String[] {p}, g); }
    void withPermissions(String[] p, Granted g) {
        if (Build.VERSION.SDK_INT < 23) { g.on(true); return; }
        ArrayList<String> need = new ArrayList<>();
        for (String s : p) if (checkSelfPermission(s) != PackageManager.PERMISSION_GRANTED) need.add(s);
        if (need.isEmpty()) { g.on(true); return; }
        int code = nextRequest++;
        pending.put(code, g);
        requestPermissions(need.toArray(new String[0]), code);
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] res) {
        Object g = pending.get(code);
        pending.remove(code);
        boolean ok = res.length > 0;
        for (int r : res) ok &= r == PackageManager.PERMISSION_GRANTED;
        if (g instanceof Granted) ((Granted) g).on(ok);
    }

    // ---- session file ----

    private final Runnable saver = this::save;
    void saveSoon() { ui.removeCallbacks(saver); ui.postDelayed(saver, 3000); }
    private File sessionFile() { return new File(getFilesDir(), "tabs.json"); }
    private void save() {
        ui.removeCallbacks(saver);
        try {
            JSONArray a = new JSONArray();
            int sel = 0;
            for (Tab t : tabs) if (!t.incognito && !t.isNtp()) { if (t == current) sel = a.length(); a.put(t.toJson()); }
            File tmp = new File(getFilesDir(), "tabs.tmp");
            Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8");
            try { w.write(new JSONObject().put("selected", sel).put("tabs", a).toString()); } finally { w.close(); }
            tmp.renameTo(sessionFile());
        } catch (Exception e) { android.util.Log.e("FireKat", "save tabs", e); }
    }
    private void restore() {
        if (!sessionFile().exists() || !Prefs.on(this, "restore", true)) return;
        try {
            byte[] b = new byte[(int) sessionFile().length()];
            DataInputStream in = new DataInputStream(new FileInputStream(sessionFile()));
            try { in.readFully(b); } finally { in.close(); }
            JSONObject o = new JSONObject(new String(b, "UTF-8"));
            JSONArray a = o.getJSONArray("tabs");
            for (int i = 0; i < a.length(); i++) tabs.add(Tab.fromJson(this, a.getJSONObject(i)));
            if (!tabs.isEmpty() && !Intent.ACTION_VIEW.equals(getIntent().getAction())) select(tabs.get(Math.min(o.optInt("selected"), tabs.size() - 1)));
        } catch (Exception e) { android.util.Log.e("FireKat", "restore tabs", e); }
    }
}
