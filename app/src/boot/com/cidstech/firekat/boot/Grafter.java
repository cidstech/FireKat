package com.cidstech.firekat.boot;

import android.os.Build;
import dalvik.system.DexFile;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Puts extra dex jars and a native library folder at the front of the app class loader, the same
 * technique MultiDex uses. Being first lets engine classes override the placeholders in the base APK.
 */
final class Grafter {
    static void graft(ClassLoader cl, ArrayList<File> files, File opt, File libs) throws Exception {
        if (Build.VERSION.SDK_INT < 14) { graftHoneycomb(cl, files, opt, libs); return; }
        Object list = field(cl, "pathList").get(cl);
        ArrayList<IOException> errors = new ArrayList<IOException>();
        Object[] dex;
        if (Build.VERSION.SDK_INT >= 23) {
            dex = (Object[]) method(list, "makePathElements", List.class, File.class, List.class).invoke(null, files, opt, errors);
        } else if (Build.VERSION.SDK_INT >= 19) {
            dex = (Object[]) method(list, "makeDexElements", ArrayList.class, File.class, ArrayList.class).invoke(null, files, opt, errors);
        } else {
            dex = (Object[]) method(list, "makeDexElements", ArrayList.class, File.class).invoke(null, files, opt);
        }
        if (!errors.isEmpty()) throw errors.get(0);
        if (files.isEmpty() || dex.length != files.size()) throw new IOException("could not load " + files);
        prepend(list, "dexElements", dex);

        if (Build.VERSION.SDK_INT < 23) {
            prepend(list, "nativeLibraryDirectories", new File[] {libs});
            return;
        }
        ArrayList<File> dirs = new ArrayList<File>();
        dirs.add(libs);
        Object[] nat;
        if (Build.VERSION.SDK_INT >= 26) {
            nat = (Object[]) method(list, "makePathElements", List.class).invoke(null, dirs);
        } else {
            nat = (Object[]) method(list, "makePathElements", List.class, File.class, List.class).invoke(null, dirs, null, errors);
        }
        prepend(list, "nativeLibraryPathElements", nat);
    }

    /** Before Android 4.0 PathClassLoader kept parallel arrays instead of a DexPathList. */
    @SuppressWarnings("unchecked")
    private static void graftHoneycomb(ClassLoader cl, ArrayList<File> files, File opt, File libs) throws Exception {
        for (int i = files.size() - 1; i >= 0; i--) {
            File jar = files.get(i);
            Field path = field(cl, "path");
            path.set(cl, jar.getPath() + ":" + path.get(cl));
            prepend(cl, "mPaths", new String[] {jar.getPath()});
            prepend(cl, "mFiles", new File[] {jar});
            prepend(cl, "mZips", new ZipFile[] {new ZipFile(jar)});
            prepend(cl, "mDexs", new DexFile[] {DexFile.loadDex(jar.getPath(), new File(opt, jar.getName() + ".dex").getPath(), 0)});
        }
        ((List<String>) field(cl, "libraryPathElements").get(cl)).add(0, libs.getPath() + File.separator);
    }

    private static void prepend(Object owner, String name, Object[] extra) throws Exception {
        Field f = field(owner, name);
        Object[] cur = (Object[]) f.get(owner);
        Object[] all = (Object[]) Array.newInstance(cur.getClass().getComponentType(), cur.length + extra.length);
        System.arraycopy(extra, 0, all, 0, extra.length);
        System.arraycopy(cur, 0, all, extra.length, cur.length);
        f.set(owner, all);
    }

    private static Field field(Object o, String name) throws NoSuchFieldException {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException up) { }
        }
        throw new NoSuchFieldException(name);
    }

    private static Method method(Object o, String name, Class<?>... args) throws NoSuchMethodException {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { Method m = c.getDeclaredMethod(name, args); m.setAccessible(true); return m; } catch (NoSuchMethodException up) { }
        }
        throw new NoSuchMethodException(name);
    }
}
