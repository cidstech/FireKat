package com.cidstech.firekat.ui;

import android.graphics.Bitmap;
import java.util.HashMap;
import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.*;

/** One tab. Its Gecko session can be dropped to save memory and rebuilt from the saved state. */
final class Tab {
    final BrowserActivity host;
    final boolean incognito;
    GeckoSession session;
    GeckoSession.SessionState state;
    String url = "", title = "";
    boolean loading, secure, exception, canBack, canForward, desktop, crashed;
    int progress;
    long lastUsed;
    Bitmap thumb;
    GeckoSession.ProgressDelegate.SecurityInformation security;
    final HashMap<String, WebExtension.Action> actions = new HashMap<>();

    Tab(BrowserActivity host, boolean incognito) { this.host = host; this.incognito = incognito; }

    boolean isNtp() { return url.length() == 0 || url.equals("about:blank"); }
    String label() { return isNtp() ? (incognito ? "New incognito tab" : "New tab") : title.length() > 0 ? title : url; }

    /** Creates the session object without opening it, as Gecko requires for window.open targets. */
    GeckoSession create() {
        if (session != null) return session;
        session = new GeckoSession(new GeckoSessionSettings.Builder().usePrivateMode(incognito)
                .useTrackingProtection(true).suspendMediaWhenInactive(!Prefs.on(host, "bg_media", true))
                .userAgentMode(desktop ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP : GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                .viewportMode(desktop ? GeckoSessionSettings.VIEWPORT_MODE_DESKTOP : GeckoSessionSettings.VIEWPORT_MODE_MOBILE).build());
        session.setProgressDelegate(progressDelegate);
        session.setNavigationDelegate(nav);
        session.setContentDelegate(content);
        session.setHistoryDelegate(history);
        session.setPromptDelegate(new Prompts(host));
        session.setPermissionDelegate(new Permissions(host));
        for (WebExtension e : Gecko.extensions.values()) attachExtension(e);
        return session;
    }

    GeckoSession open() {
        create();
        if (!session.isOpen()) {
            session.open(Gecko.start(host));
            if (state != null) session.restoreState(state);
            else if (!isNtp()) session.loadUri(url);
        }
        crashed = false;
        return session;
    }

    void load(String u) {
        url = u;
        state = null;
        if (session != null && session.isOpen()) session.loadUri(u); else open();
    }

    void setDesktop(boolean on) {
        desktop = on;
        if (session == null) return;
        session.getSettings().setUserAgentMode(on ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        session.getSettings().setViewportMode(on ? GeckoSessionSettings.VIEWPORT_MODE_DESKTOP : GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        session.reload();
    }

    /** Frees the page but keeps the tab; selecting it again restores history and scroll position. */
    void discard() {
        if (session == null) return;
        if (session.isOpen()) session.close();
        session = null;
        loading = false;
        actions.clear();
    }

    void attachExtension(WebExtension ext) {
        if (session == null) return;
        WebExtension.SessionController c = session.getWebExtensionController();
        c.setActionDelegate(ext, new WebExtension.ActionDelegate() {
            @Override public void onBrowserAction(WebExtension e, GeckoSession s, WebExtension.Action a) { actions.put(e.id, a); }
            @Override public GeckoResult<GeckoSession> onTogglePopup(WebExtension e, WebExtension.Action a) { return Gecko.popup(e); }
            @Override public GeckoResult<GeckoSession> onOpenPopup(WebExtension e, WebExtension.Action a) { return Gecko.popup(e); }
        });
        c.setTabDelegate(ext, new WebExtension.SessionTabDelegate() {
            @Override public GeckoResult<AllowOrDeny> onCloseTab(WebExtension e, GeckoSession s) { host.closeTab(Tab.this); return GeckoResult.allow(); }
            @Override public GeckoResult<AllowOrDeny> onUpdateTab(WebExtension e, GeckoSession s, WebExtension.UpdateTabDetails d) {
                if (Boolean.TRUE.equals(d.active)) host.select(Tab.this);
                return GeckoResult.allow();
            }
        });
    }

    private final GeckoSession.ProgressDelegate progressDelegate = new GeckoSession.ProgressDelegate() {
        @Override public void onPageStart(GeckoSession s, String u) { loading = true; progress = 5; security = null; secure = false; host.changed(Tab.this); }
        @Override public void onPageStop(GeckoSession s, boolean ok) { loading = false; progress = 100; host.changed(Tab.this); host.saveSoon(); }
        @Override public void onProgressChange(GeckoSession s, int p) { progress = p; host.changed(Tab.this); }
        @Override public void onSecurityChange(GeckoSession s, SecurityInformation i) { security = i; secure = i.isSecure; exception = i.isException; host.changed(Tab.this); }
        @Override public void onSessionStateChange(GeckoSession s, GeckoSession.SessionState st) { state = st; }
    };

    private final Compat.Nav nav = new Compat.Nav() {
        @Override void location(GeckoSession s, String u) {
            // Keep the address the user asked for while an error page (a data: document) is showing.
            if (u != null && !u.startsWith("data:text/html;charset=utf-8;x=firekat")) { url = u; title = ""; }
            host.changed(Tab.this);
        }
        @Override public void onCanGoBack(GeckoSession s, boolean b) { canBack = b; host.changed(Tab.this); }
        @Override public void onCanGoForward(GeckoSession s, boolean b) { canForward = b; host.changed(Tab.this); }
        @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s, LoadRequest r) {
            return host.handleExternal(r.uri, r.hasUserGesture || r.isDirectNavigation) ? GeckoResult.deny() : GeckoResult.allow();
        }
        @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String uri) {
            return GeckoResult.fromValue(host.newTabForGecko(incognito, true));
        }
        @Override public GeckoResult<String> onLoadError(GeckoSession s, String uri, WebRequestError e) {
            return GeckoResult.fromValue(ErrorPage.build(host, uri, e));
        }
    };

    private final GeckoSession.HistoryDelegate history = new GeckoSession.HistoryDelegate() {
        @Override public GeckoResult<Boolean> onVisited(GeckoSession s, String u, String last, int flags) {
            if (incognito || !u.startsWith("http") || (flags & VISIT_TOP_LEVEL) == 0 || (flags & VISIT_UNRECOVERABLE_ERROR) != 0) return GeckoResult.fromValue(false);
            Store.get(host).visit(u);
            return GeckoResult.fromValue(true);
        }
    };

    private final GeckoSession.ContentDelegate content = new GeckoSession.ContentDelegate() {
        @Override public void onFirstContentfulPaint(GeckoSession s) { Gecko.pageDrawn(host); }
        @Override public void onTitleChange(GeckoSession s, String t) {
            title = t == null ? "" : t;
            if (!incognito && title.length() > 0) Store.get(host).title(url, title);
            host.changed(Tab.this);
        }
        @Override public void onCloseRequest(GeckoSession s) { host.closeTab(Tab.this); }
        @Override public void onFullScreen(GeckoSession s, boolean on) { host.setFullscreen(on); }
        @Override public void onContextMenu(GeckoSession s, int x, int y, ContextElement e) { host.showContextMenu(Tab.this, e); }
        @Override public void onExternalResponse(GeckoSession s, WebResponse r) { Downloads.confirm(host, r); }
        @Override public void onCrash(GeckoSession s) { lost(); crashed = true; host.changed(Tab.this); }
        @Override public void onKill(GeckoSession s) { lost(); host.changed(Tab.this); } // killed for memory; reloads on demand
        private void lost() { session = null; loading = false; actions.clear(); host.sessionLost(Tab.this); }
    };

    JSONObject toJson() throws JSONException {
        return new JSONObject().put("url", url).put("title", title).put("desktop", desktop).put("state", state == null ? null : state.toString());
    }
    static Tab fromJson(BrowserActivity host, JSONObject o) {
        Tab t = new Tab(host, false);
        t.url = o.optString("url"); t.title = o.optString("title"); t.desktop = o.optBoolean("desktop");
        String s = o.optString("state", null);
        if (s != null) try { t.state = GeckoSession.SessionState.fromString(s); } catch (Exception e) { t.state = null; }
        return t;
    }
}
