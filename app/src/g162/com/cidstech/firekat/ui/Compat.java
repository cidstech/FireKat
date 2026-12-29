package com.cidstech.firekat.ui;

import java.util.List;
import org.mozilla.geckoview.*;

/** The few GeckoView signatures that differ between engines. This file is for current Gecko. */
final class Compat {
    interface Ask { void ask(WebExtension ext, String[] permissions, GeckoResult<Boolean> answer); }

    abstract static class Nav implements GeckoSession.NavigationDelegate {
        abstract void location(GeckoSession s, String url);
        @Override public void onLocationChange(GeckoSession s, String url, List<GeckoSession.PermissionDelegate.ContentPermission> p, Boolean gesture) { location(s, url); }
    }

    static WebExtensionController.PromptDelegate installPrompt(final Ask ask) {
        return new WebExtensionController.PromptDelegate() {
            private GeckoResult<Boolean> run(WebExtension e, String[] perms) {
                GeckoResult<Boolean> r = new GeckoResult<>();
                ask.ask(e, perms, r);
                return r;
            }
            @Override public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(WebExtension e, String[] p, String[] origins, String[] data) {
                return run(e, p).map(ok -> new WebExtension.PermissionPromptResponse(ok, false, false));
            }
            @Override public GeckoResult<AllowOrDeny> onUpdatePrompt(WebExtension e, String[] p, String[] origins, String[] data) {
                return run(e, p).map(ok -> ok ? AllowOrDeny.ALLOW : AllowOrDeny.DENY);
            }
            @Override public GeckoResult<AllowOrDeny> onOptionalPrompt(WebExtension e, String[] p, String[] origins, String[] data) {
                return run(e, p).map(ok -> ok ? AllowOrDeny.ALLOW : AllowOrDeny.DENY);
            }
        };
    }
}
