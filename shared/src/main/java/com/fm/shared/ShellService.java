package com.fm.shared;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Runs inside the Shizuku server process (uid shell) — can read Android/data. */
public class ShellService extends IShell.Stub {
    public ShellService() {}

    @Override public void destroy() { System.exit(0); }

    @Override public String exec(String cmd) {
        try {
            ProcessBuilder pb = new ProcessBuilder("sh", "-c", cmd);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process p = pb.start();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            InputStream in = p.getInputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) { if (bo.size() < 900_000) bo.write(b, 0, n); }
            p.waitFor();
            return bo.toString("UTF-8");
        } catch (Exception e) { return ""; }
    }
}
