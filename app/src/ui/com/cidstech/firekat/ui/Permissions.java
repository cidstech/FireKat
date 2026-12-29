package com.cidstech.firekat.ui;

import android.app.AlertDialog;
import org.mozilla.geckoview.*;
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.*;

/** Site permission questions: location, notifications, camera, microphone. */
final class Permissions implements GeckoSession.PermissionDelegate {
    private final BrowserActivity a;
    Permissions(BrowserActivity a) { this.a = a; }

    @Override public void onAndroidPermissionsRequest(GeckoSession s, String[] perms, Callback cb) {
        a.withPermissions(perms, ok -> { if (ok) cb.grant(); else cb.reject(); });
    }
    @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s, ContentPermission p) {
        String what;
        switch (p.permission) {
            case PERMISSION_GEOLOCATION: what = "know your location"; break;
            case PERMISSION_DESKTOP_NOTIFICATION: return GeckoResult.fromValue(ContentPermission.VALUE_DENY); // no push service here
            case PERMISSION_PERSISTENT_STORAGE: what = "store data permanently"; break;
            case PERMISSION_MEDIA_KEY_SYSTEM_ACCESS: what = "play protected content"; break;
            case PERMISSION_AUTOPLAY_INAUDIBLE: return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW);
            case PERMISSION_AUTOPLAY_AUDIBLE: return GeckoResult.fromValue(Prefs.on(a, "autoplay", false) ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY);
            case PERMISSION_STORAGE_ACCESS: what = "use its cookies on this site"; break;
            default: return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
        }
        GeckoResult<Integer> r = new GeckoResult<>();
        String who = p.permission == PERMISSION_STORAGE_ACCESS && p.thirdPartyOrigin != null ? p.thirdPartyOrigin : p.uri;
        new AlertDialog.Builder(a).setTitle(Ui.host(who)).setMessage("wants to " + what)
                .setPositiveButton("Allow", (d, w) -> r.complete(ContentPermission.VALUE_ALLOW))
                .setNegativeButton("Block", (d, w) -> r.complete(ContentPermission.VALUE_DENY))
                .setOnCancelListener(d -> r.complete(ContentPermission.VALUE_PROMPT)).show();
        return r;
    }
    @Override public void onMediaPermissionRequest(GeckoSession s, String uri, MediaSource[] video, MediaSource[] audio, MediaCallback cb) {
        MediaSource v = video != null && video.length > 0 ? video[0] : null, m = audio != null && audio.length > 0 ? audio[0] : null;
        new AlertDialog.Builder(a).setTitle(Ui.host(uri)).setMessage("wants to use your " + (v != null && m != null ? "camera and microphone" : v != null ? "camera" : "microphone"))
                .setPositiveButton("Allow", (d, w) -> cb.grant(v, m)).setNegativeButton("Block", (d, w) -> cb.reject()).setOnCancelListener(d -> cb.reject()).show();
    }
}
