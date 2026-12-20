package com.fm.pro;

import android.content.Context;
import android.os.Build;
import dalvik.system.DexClassLoader;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class Engine {
    interface Progress { void on(long done, long total); }
    private static volatile ClassLoader loader;

    static File dir(Context c) { return new File(c.getFilesDir(), "engine/" + BuildConfig.ENGINE_TAG); }

    static synchronized ClassLoader load(Context c) {
        if (loader != null) return loader;
        File d = dir(c), apk = new File(d, "engine.apk");
        if (!new File(d, "ok").exists() || !apk.exists()) return null;
        loader = new DexClassLoader(apk.getPath(), null, new File(d, "lib").getPath(), Engine.class.getClassLoader());
        return loader;
    }

    static void install(Context c, Progress p) throws Exception {
        if (!Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a")) throw new IOException("Cần thiết bị arm64-v8a");
        File d = dir(c); deleteRec(d); d.mkdirs();
        File part = new File(d, "engine.part");
        HttpURLConnection h = (HttpURLConnection) new URL(BuildConfig.ENGINE_URL).openConnection();
        h.setConnectTimeout(20000); h.setReadTimeout(30000);
        if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
        long total = h.getContentLengthLong(), done = 0;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(part)) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) { out.write(b, 0, n); md.update(b, 0, n); done += n; p.on(done, total); }
        }
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest()) sb.append(String.format("%02x", x));
        if (!BuildConfig.ENGINE_SHA.isEmpty() && !sb.toString().equalsIgnoreCase(BuildConfig.ENGINE_SHA))
            throw new IOException("Sai mã SHA-256 của engine");
        File apk = new File(d, "engine.apk");
        if (!part.renameTo(apk)) throw new IOException("rename failed");
        File lib = new File(d, "lib"); lib.mkdirs();
        try (ZipFile z = new ZipFile(apk)) {
            for (java.util.Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements();) {
                ZipEntry e = en.nextElement();
                if (e.getName().startsWith("lib/arm64-v8a/") && e.getName().endsWith(".so")) {
                    File o = new File(lib, new File(e.getName()).getName());
                    try (InputStream in = z.getInputStream(e); OutputStream out = new FileOutputStream(o)) {
                        byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    }
                }
            }
        }
        apk.setReadOnly(); // Android 14+: dynamically loaded code must be read-only
        new File(d, "ok").createNewFile();
        File[] old = d.getParentFile().listFiles();
        if (old != null) for (File f : old) if (!f.equals(d)) deleteRec(f);
    }

    static synchronized void reset() { loader = null; }

    static void saveCrash(Context c, Throwable t) {
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(sw));
            try (FileWriter w = new FileWriter(new File(c.getFilesDir(), "crash.txt"))) {
                w.write("Android " + Build.VERSION.SDK_INT + " / " + Build.MODEL + "\n" + sw);
            }
        } catch (Throwable ignored) {}
    }

    static void deleteRec(File f) {
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteRec(x);
        f.setWritable(true); f.delete();
    }
}
