package com.cidstech.firekat.ui;

import java.util.List;
import org.mozilla.geckoview.*;

/** The few GeckoView signatures that differ between engines. This file is for Gecko 115-118. */
final class Compat {
    interface Ask { void ask(WebExtension ext, String[] permissions, GeckoResult<Boolean> answer); }

    abstract static class Nav implements GeckoSession.NavigationDelegate {
        abstract void location(GeckoSession s, String url);
        @Override public void onLocationChange(GeckoSession s, String url, List<GeckoSession.PermissionDelegate.ContentPermission> p) { location(s, url); }
    }

    static WebExtensionController.PromptDelegate installPrompt(final Ask ask) {
        return new WebExtensionController.PromptDelegate() {
            private GeckoResult<AllowOrDeny> run(WebExtension e, String[] perms) {
                GeckoResult<Boolean> r = new GeckoResult<>();
                ask.ask(e, perms, r);
                return r.map(ok -> ok ? AllowOrDeny.ALLOW : AllowOrDeny.DENY);
            }
            @Override public GeckoResult<AllowOrDeny> onInstallPrompt(WebExtension e) { return run(e, e.metaData.permissions); }
            @Override public GeckoResult<AllowOrDeny> onUpdatePrompt(WebExtension o, WebExtension n, String[] p, String[] origins) { return run(n, p); }
            @Override public GeckoResult<AllowOrDeny> onOptionalPrompt(WebExtension e, String[] p, String[] origins) { return run(e, p); }
        };
    }
}
