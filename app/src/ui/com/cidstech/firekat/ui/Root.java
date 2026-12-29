package com.cidstech.firekat.ui;

import android.content.Context;
import java.io.*;
import java.security.MessageDigest;
import java.security.cert.*;
import java.util.*;

/**
 * Optional extras for rooted devices. Everything here writes to /system, records what it did in
 * files/root-undo, and can be reversed. Nothing in the browser itself depends on root.
 */
final class Root {
    private static final String CA = "/system/etc/security/cacerts";
    interface Done { void done(boolean ok, String message); }

    /** Runs a script as root. The script ends by printing FK_OK, which is how success is recognised. */
    private static String su(File script) throws IOException, InterruptedException {
        Process p = new ProcessBuilder("su", "-c", "sh " + script.getPath()).redirectErrorStream(true).start();
        p.getOutputStream().close();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        InputStream in = p.getInputStream();
        byte[] b = new byte[4096];
        for (int n; (n = in.read(b)) > 0;) o.write(b, 0, n);
        p.waitFor();
        return o.toString("UTF-8");
    }

    private static void run(BrowserLike a, String body, String okMessage, Done cb) {
        new Thread("root") {
            @Override public void run() {
                boolean ok = false;
                String msg;
                try {
                    File f = new File(a.context().getFilesDir(), "root.sh");
                    write(f, "set -e\nmount -o remount,rw /system || mount -o remount,rw /\n" + body
                            + "\nsync\n(mount -o remount,ro /system || mount -o remount,ro / || true) 2>/dev/null\necho FK_OK\n");
                    String out = su(f);
                    ok = out.contains("FK_OK");
                    msg = ok ? okMessage : "Root command failed: " + out.trim();
                } catch (Exception e) { msg = "Root is not available: " + e.getMessage(); }
                final boolean k = ok; final String m = msg;
                a.post(() -> cb.done(k, m));
            }
        }.start();
    }
    interface BrowserLike { Context context(); void post(Runnable r); }

    /** Adds CA roots the system store lacks, so other apps on the device benefit too. Never replaces a file. */
    static void installCerts(BrowserLike a, Done cb) {
        new Thread("root-certs") {
            @Override public void run() {
                try {
                    Context c = a.context();
                    File dir = new File(c.getFilesDir(), "newcerts");
                    dir.mkdirs();
                    File[] old = dir.listFiles();
                    if (old != null) for (File f : old) f.delete();
                    Set<String> have = new HashSet<>();
                    CertificateFactory cf = CertificateFactory.getInstance("X.509");
                    File[] sys = new File(CA).listFiles();
                    if (sys == null) { a.post(() -> cb.done(false, "This Android version has no certificate folder (it arrived in 4.0)")); return; }
                    for (File f : sys) try (InputStream in = new FileInputStream(f)) { have.add(hex(cf.generateCertificate(in).getEncoded())); } catch (Exception skip) { }
                    Set<String> names = new HashSet<>();
                    for (File f : sys) names.add(f.getName());
                    int n = 0;
                    StringBuilder undo = new StringBuilder();
                    File upd = new File(c.getFilesDir(), "cacert.pem");
                    try (InputStream in = new BufferedInputStream(upd.exists() ? new FileInputStream(upd) : c.getAssets().open("cacert.pem"))) {
                        for (java.security.cert.Certificate x : pem(cf, in)) {
                            byte[] der = x.getEncoded();
                            if (!have.add(hex(der))) continue;
                            String base = subjectHashOld((X509Certificate) x), name;
                            int i = 0;
                            do name = base + "." + i++; while (!names.add(name));
                            write(new File(dir, name), "-----BEGIN CERTIFICATE-----\n" + android.util.Base64.encodeToString(der, android.util.Base64.DEFAULT) + "-----END CERTIFICATE-----\n");
                            undo.append("rm -f ").append(CA).append('/').append(name).append('\n');
                            n++;
                        }
                    }
                    if (n == 0) { a.post(() -> cb.done(true, "The system store already has every current root")); return; }
                    File u = new File(c.getFilesDir(), "root-undo-certs");
                    write(u, (u.exists() ? read(u) : "") + undo);
                    Root.run(a, "for f in " + dir + "/*; do cat $f > " + CA + "/${f##*/}; chmod 644 " + CA + "/${f##*/}; done",
                            "Added " + n + " current CA roots for every app. Restart the device to apply.", cb);
                } catch (Exception e) { a.post(() -> cb.done(false, String.valueOf(e.getMessage()))); }
            }
        }.start();
    }
    static boolean canUndoCerts(Context c) { return new File(c.getFilesDir(), "root-undo-certs").exists(); }
    static void undoCerts(BrowserLike a, Done cb) {
        File u = new File(a.context().getFilesDir(), "root-undo-certs");
        try { run(a, read(u), "Removed the CA roots FireKat added. Restart the device to apply.", (ok, m) -> { if (ok) u.delete(); cb.done(ok, m); }); }
        catch (IOException e) { cb.done(false, e.getMessage()); }
    }

    /** System-wide ad blocking from a hosts list. The original hosts file is kept beside it. */
    static void installHosts(BrowserLike a, File list, Done cb) {
        run(a, "[ -f /system/etc/hosts.firekat ] || cat /system/etc/hosts > /system/etc/hosts.firekat\ncat /system/etc/hosts.firekat " + list + " > /system/etc/hosts\nchmod 644 /system/etc/hosts",
                "System-wide ad blocking is on. Apps may need a restart.", cb);
    }
    static void undoHosts(BrowserLike a, Done cb) {
        run(a, "[ -f /system/etc/hosts.firekat ]\ncat /system/etc/hosts.firekat > /system/etc/hosts\nrm /system/etc/hosts.firekat", "Original hosts file restored.", cb);
    }

    private static List<java.security.cert.Certificate> pem(CertificateFactory cf, InputStream in) throws Exception {
        // Parsed one at a time: old Android providers choke on the comments between bundle entries.
        List<java.security.cert.Certificate> out = new ArrayList<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "US-ASCII"));
        StringBuilder sb = null;
        for (String l; (l = r.readLine()) != null;) {
            if (l.startsWith("-----BEGIN CERT")) sb = new StringBuilder();
            else if (l.startsWith("-----END CERT") && sb != null) {
                try { out.add(cf.generateCertificate(new ByteArrayInputStream(android.util.Base64.decode(sb.toString(), 0)))); } catch (CertificateException unsupportedHere) { }
                sb = null;
            } else if (sb != null) sb.append(l);
        }
        return out;
    }
    /** OpenSSL's subject_hash_old, the file naming Android uses: first 4 bytes of MD5(subject), little-endian. */
    static String subjectHashOld(X509Certificate x) throws Exception {
        byte[] d = MessageDigest.getInstance("MD5").digest(x.getSubjectX500Principal().getEncoded());
        return String.format(Locale.US, "%02x%02x%02x%02x", d[3], d[2], d[1], d[0]);
    }
    private static String hex(byte[] der) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-1").digest(der)) s.append(String.format(Locale.US, "%02x", b));
        return s.toString();
    }
    private static void write(File f, String s) throws IOException { try (Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8")) { w.write(s); } }
    private static String read(File f) throws IOException {
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) { byte[] b = new byte[(int) f.length()]; in.readFully(b); return new String(b, "UTF-8"); }
    }
}
