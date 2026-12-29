package com.cidstech.firekat.ui;

import android.content.Context;
import android.text.TextUtils;
import android.util.Base64;
import java.io.*;
import org.mozilla.geckoview.WebRequestError;

/** Kit-themed replacement for Gecko's network error pages. */
final class ErrorPage {
    static String build(Context c, String uri, WebRequestError e) {
        String head, body;
        switch (e.category) {
            case WebRequestError.ERROR_CATEGORY_SECURITY:
                head = "Kit doesn't trust this connection";
                body = "The site's certificate could not be verified, so FireKat stopped before sending anything. Check that this device's date and time are correct. If they are, someone may be interfering with the connection.";
                break;
            case WebRequestError.ERROR_CATEGORY_SAFEBROWSING:
                head = "Kit smells trouble"; body = "This site has been reported as harmful."; break;
            case WebRequestError.ERROR_CATEGORY_URI:
                head = "Kit can't find that site"; body = "Check the address for typing mistakes, or check that this device is online."; break;
            case WebRequestError.ERROR_CATEGORY_PROXY:
                head = "The proxy isn't answering"; body = "Check this device's proxy settings."; break;
            default:
                head = "Kit came unplugged"; body = "The page could not be loaded. Check the connection and try again.";
        }
        String u = uri == null ? "" : uri;
        String html = "<!doctype html><meta name=viewport content='width=device-width'><title>" + head + "</title><style>"
                + "body{background:#f0f0f0;color:#555;font:16px Roboto,sans-serif;text-align:center;padding:8% 24px}h1{color:#333;font-weight:300}"
                + "img{width:240px;max-width:70%}small{color:#999;word-break:break-all}a{display:inline-block;margin:20px;padding:12px 28px;background:#33b5e5;color:#fff;text-decoration:none}"
                + "@media(prefers-color-scheme:dark){body{background:#1b1b1b;color:#bbb}h1{color:#eee}}</style><img src='data:image/png;base64," + kit(c) + "'><h1>" + head
                + "</h1><p>" + body + "</p>" + (u.startsWith("http") ? "<a href=\"" + TextUtils.htmlEncode(u) + "\">Try again</a>" : "")
                + "<p><small>" + TextUtils.htmlEncode(u) + "<br>Error " + e.category + "/" + e.code + "</small></p>";
        try { return "data:text/html;charset=utf-8;x=firekat;base64," + Base64.encodeToString(html.getBytes("UTF-8"), Base64.NO_WRAP); }
        catch (UnsupportedEncodingException x) { return null; }
    }
    private static String kit(Context c) {
        try {
            InputStream in = c.getAssets().open("kit_plug.png");
            try {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0;) o.write(b, 0, n);
                return Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
            } finally { in.close(); }
        } catch (IOException e) { return ""; }
    }
}
