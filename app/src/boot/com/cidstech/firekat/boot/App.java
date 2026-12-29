package com.cidstech.firekat.boot;

import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;

/**
 * Runs first in every FireKat process, including Gecko's child processes. If the engine for this
 * device is unpacked, it is grafted onto the class loader before any component is created.
 */
public class App extends Application {
    public static final String TAG = "FireKat";
    private static Engine sEngine;
    private static boolean sGrafted;
    private ApplicationInfo mInfo;

    public static Engine engine() { return sEngine; }
    public static boolean grafted() { return sGrafted; }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        sEngine = Engine.pick(base);
        graft();
    }

    /** Safe to call again after a first-run install; returns whether the engine is usable. */
    public boolean graft() {
        if (sGrafted) return true;
        if (sEngine == null || !sEngine.isReady()) return false;
        try {
            Grafter.graft(getClassLoader(), sEngine.codeJars(), sEngine.optDir(), sEngine.libDir());
            sGrafted = true;
            preload(sEngine.libDir());
        } catch (Throwable t) {
            Log.e(TAG, "engine graft failed", t);
        }
        return sGrafted;
    }

    /**
     * From Android 7 the linker does not look for dependencies next to a library in our own folder,
     * but it does accept ones already loaded. So load Gecko's small shared libraries up front, in the
     * dependency order worked out at build time. libxul itself is left for Gecko to load.
     * Older versions do not need it, and on 4.4 Gecko crashed sooner with it than without.
     */
    private static void preload(java.io.File dir) {
        if (android.os.Build.VERSION.SDK_INT < 24) return;
        try {
            java.io.BufferedReader in = new java.io.BufferedReader(new java.io.FileReader(new java.io.File(dir, "order.txt")));
            try {
                for (String n; (n = in.readLine()) != null;) {
                    try { System.load(new java.io.File(dir, n).getPath()); }
                    catch (UnsatisfiedLinkError e) { Log.w(TAG, "could not preload " + n, e); }
                }
            } finally { in.close(); }
        } catch (java.io.IOException e) { Log.w(TAG, "no load order", e); }
    }

    // Gecko finds omni.ja (and resource://android/) through this path...
    @Override public String getPackageResourcePath() {
        return sGrafted ? sEngine.engineApk().getPath() : super.getPackageResourcePath();
    }

    // ...and its native libraries through this one.
    @Override public ApplicationInfo getApplicationInfo() {
        ApplicationInfo real = super.getApplicationInfo();
        if (!sGrafted) return real;
        if (mInfo == null) {
            mInfo = new ApplicationInfo(real);
            mInfo.nativeLibraryDir = sEngine.libDir().getPath();
        }
        return mInfo;
    }
}
