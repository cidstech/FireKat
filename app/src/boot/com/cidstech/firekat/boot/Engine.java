package com.cidstech.firekat.boot;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;
import org.tukaani.xz.XZInputStream;

/** One bundled Gecko build: which one fits this device, where it lives, and how to unpack it. */
public final class Engine {
    public interface Progress { void onProgress(long done, long total); }

    public final String id, abi, geckoVersion;
    private final String build;
    private final long total;
    private final File dir;

    private Engine(Context c, String id, String abi, Properties p) {
        this.id = id;
        this.abi = abi;
        geckoVersion = p.getProperty("gecko", "?");
        build = p.getProperty("build", "0");
        total = Long.parseLong(p.getProperty("size.common", "0")) + Long.parseLong(p.getProperty("size." + abi, "0"));
        dir = new File(c.getDir("engine", 0), id + "-" + build);
    }

    static Engine pick(Context c) {
        String abi = abi(c);
        // Newest engine first; each lists the ABIs and API levels it can run on.
        for (String id : new String[] {"g162", "p162", "g115"}) {
            Properties p = new Properties();
            try {
                InputStream in = c.getAssets().open("engines/" + id + "/meta.properties");
                try { p.load(in); } finally { in.close(); }
            } catch (IOException missing) {
                continue;
            }
            boolean abiOk = (" " + p.getProperty("abis", "") + " ").contains(" " + abi + " ");
            if (abiOk && Build.VERSION.SDK_INT >= Integer.parseInt(p.getProperty("minSdk", "99"))) {
                return new Engine(c, id, abi, p);
            }
        }
        return null;
    }

    /** The ABI Android chose for our process (not merely the best one the CPU has). */
    @SuppressWarnings("deprecation")
    static String abi(Context c) {
        ApplicationInfo ai = c.getApplicationInfo();
        String lib = ai.nativeLibraryDir == null ? "" : ai.nativeLibraryDir;
        if (lib.endsWith("/arm64")) return "arm64-v8a";
        if (lib.endsWith("/arm")) return "armeabi-v7a";
        if (lib.endsWith("/x86")) return "x86";
        return Build.CPU_ABI;
    }

    File libDir() { return new File(dir, "lib"); }
    File optDir() { return new File(dir, "opt"); }
    /** One dex file per jar, because Android 4.x only ever reads the first one in a jar. */
    java.util.ArrayList<File> codeJars() {
        java.util.ArrayList<File> jars = new java.util.ArrayList<File>();
        for (int i = 1; ; i++) {
            File f = new File(dir, "code" + i + ".jar");
            if (!f.exists()) return jars;
            jars.add(f);
        }
    }
    File engineApk() { return new File(dir, "engine.apk"); }
    private File marker() { return new File(dir, "ready"); }

    public boolean isReady() { return marker().exists(); }
    public long size() { return total; }

    public void install(Context c, Progress cb) throws IOException {
        File root = dir.getParentFile();
        File[] old = root.listFiles();
        if (old != null) for (File f : old) delete(f); // previous versions or a half-finished install
        if (root.getUsableSpace() < total + (40L << 20)) {
            throw new IOException("Not enough storage: FireKat needs " + ((total >> 20) + 40) + " MB free");
        }
        if (!libDir().mkdirs() || !optDir().mkdirs()) throw new IOException("Cannot create " + dir);
        long done = unpack(c, "common", 0, cb);
        unpack(c, abi, done, cb);
        if (!marker().createNewFile()) throw new IOException("Cannot finish install");
    }

    /** Pack format: repeated [UTF name][long size][bytes], xz-compressed. */
    private long unpack(Context c, String pack, long done, Progress cb) throws IOException {
        InputStream raw = c.getAssets().open("engines/" + id + "/" + pack + ".pack");
        DataInputStream in = new DataInputStream(new BufferedInputStream(new XZInputStream(raw), 1 << 16));
        try {
            byte[] buf = new byte[1 << 16];
            while (true) {
                String name;
                try { name = in.readUTF(); } catch (EOFException end) { return done; }
                long left = in.readLong();
                File out = new File(dir, name);
                if (!out.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) {
                    throw new IOException("Bad entry " + name);
                }
                OutputStream os = new FileOutputStream(out);
                try {
                    while (left > 0) {
                        int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                        if (n < 0) throw new EOFException(name);
                        os.write(buf, 0, n);
                        left -= n;
                        done += n;
                        cb.onProgress(done, total);
                    }
                } finally { os.close(); }
                if (name.endsWith(".so")) { out.setReadable(true, false); out.setExecutable(true, false); }
            }
        } finally { in.close(); }
    }

    private static void delete(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) delete(k);
        f.delete();
    }
}
