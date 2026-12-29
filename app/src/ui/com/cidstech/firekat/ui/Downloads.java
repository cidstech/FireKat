package com.cidstech.firekat.ui;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.Locale;
import java.util.Map;
import java.util.regex.*;
import org.mozilla.geckoview.WebResponse;

/** Saves responses streamed by Gecko itself, so downloads get the same TLS stack and cookies as pages. */
final class Downloads {
    static void confirm(BrowserActivity a, WebResponse r) {
        if (r.body == null) { Ui.toast(a, "Nothing to download"); return; }
        String mime = header(r, "content-type");
        int semi = mime.indexOf(';');
        final String type = (semi >= 0 ? mime.substring(0, semi) : mime).trim();
        final String name = name(r.uri, header(r, "content-disposition"), type);
        new AlertDialog.Builder(a).setTitle("Download file?").setMessage(name + "\nfrom " + Ui.host(r.uri))
                .setPositiveButton("Download", (d, w) -> a.withPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                        ok -> { if (ok) save(a, r.body, r.uri, name, type); else { close(r.body); Ui.toast(a, "Storage permission is needed to download"); } }))
                .setNegativeButton("Cancel", (d, w) -> close(r.body)).setOnCancelListener(d -> close(r.body)).show();
    }

    static void save(BrowserActivity a, InputStream in, String url, String name, String mime) {
        final Context c = a.getApplicationContext();
        Ui.toast(c, "Downloading " + name);
        new Thread("download") {
            @Override public void run() {
                String msg;
                File out = null;
                try {
                    File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    dir.mkdirs();
                    out = new File(dir, name);
                    int dot = name.lastIndexOf('.');
                    for (int i = 1; out.exists(); i++) out = new File(dir, dot > 0 ? name.substring(0, dot) + "-" + i + name.substring(dot) : name + "-" + i);
                    OutputStream os = new BufferedOutputStream(new FileOutputStream(out));
                    try { byte[] b = new byte[32768]; for (int n; (n = in.read(b)) >= 0;) os.write(b, 0, n); } finally { os.close(); }
                    Store.get(c).add("downloads", out.getPath(), out.getName());
                    // Hand it to the system Downloads app, which also posts the "complete" notification.
                    ((DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE)).addCompletedDownload(out.getName(), Ui.host(url) + " ", true,
                            mime.length() == 0 ? "application/octet-stream" : mime, out.getPath(), Math.max(1, out.length()), true);
                    msg = "Saved " + out.getName();
                } catch (Exception e) {
                    if (out != null && e instanceof IOException) out.delete();
                    msg = "Download failed: " + e.getMessage();
                } finally { close(in); }
                final String m = msg;
                a.runOnUiThread(() -> Ui.toast(c, m));
            }
        }.start();
    }

    private static String header(WebResponse r, String k) {
        for (Map.Entry<String, String> e : r.headers.entrySet()) if (k.equalsIgnoreCase(e.getKey())) return e.getValue();
        return "";
    }

    static String name(String url, String disposition, String mime) {
        String n = null;
        Matcher star = Pattern.compile("filename\\*\\s*=\\s*[\\w-]+'[^']*'([^;]+)", Pattern.CASE_INSENSITIVE).matcher(disposition);
        Matcher plain = Pattern.compile("filename\\s*=\\s*(\"([^\"]*)\"|[^;]+)", Pattern.CASE_INSENSITIVE).matcher(disposition);
        if (star.find()) n = Uri.decode(star.group(1).trim());
        else if (plain.find()) n = plain.group(2) != null ? plain.group(2) : plain.group(1).trim();
        if (n == null || n.length() == 0) n = Uri.parse(url).getLastPathSegment();
        if (n == null || n.length() == 0) n = "download";
        n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("^\\.+", "_");
        if (n.length() > 100) n = n.substring(n.length() - 100);
        if (n.indexOf('.') < 0) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime.toLowerCase(Locale.US));
            if (ext != null) n += "." + ext;
        }
        return n;
    }
    static void close(Closeable c) { try { c.close(); } catch (IOException ignored) { } }
}
