package com.gate4.installer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Runs commands through an already-rooted shell.
 *
 * Two common root providers are probed:
 *   - a "su" found in PATH (KernelSU/Magisk manager grants it)
 *   - Cleanroot's /data/local/tmp/su (this is what the ADB-based gate4 flow used)
 *
 * Everything is executed with ProcessBuilder argv arrays (no shell string building
 * for the su invocation itself) and with a hard timeout so a stuck root prompt
 * cannot freeze the UI thread.
 */
final class RootShell {
    static final class Result {
        final int code;
        final String output;
        final boolean timedOut;

        Result(int code, String output, boolean timedOut) {
            this.code = code;
            this.output = output == null ? "" : output;
            this.timedOut = timedOut;
        }

        boolean ok() {
            return code == 0 && !timedOut;
        }
    }

    private static final String[] CANDIDATES = new String[]{
            "su",
            "/data/local/tmp/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/debug_ramdisk/su"
    };

    private static String suPath;
    private static String suDescription = "";
    private static String lastProbe = "";

    private RootShell() {
    }

    static synchronized String path() {
        return suPath;
    }

    static synchronized String description() {
        return suDescription;
    }

    static synchronized String probeLog() {
        return lastProbe;
    }

    static synchronized boolean hasRoot() {
        return suPath != null;
    }

    /**
     * Probes every candidate and remembers the first one that can run 'id' as uid 0.
     * The probe output is kept for the diagnostic report / UI.
     */
    static synchronized Result discover() {
        StringBuilder probe = new StringBuilder();
        for (String candidate : CANDIDATES) {
            Result r = runArgv(new String[]{candidate, "-c", "id"}, 12000L);
            String one = r.output.replace('\n', ' ').replace('\r', ' ').trim();
            if (one.length() > 400) one = one.substring(0, 400) + "…";
            probe.append(candidate).append(" -> exit=").append(r.code)
                    .append(r.timedOut ? " timeout" : "")
                    .append(" out=").append(one).append('\n');
            if (r.ok() && r.output.contains("uid=0")) {
                suPath = candidate;
                suDescription = candidate;
                lastProbe = probe.toString();
                return r;
            }
        }
        suPath = null;
        suDescription = "";
        lastProbe = probe.toString();
        return new Result(-1, probe.toString(), false);
    }

    /** Runs a shell command via the previously discovered su. */
    static Result run(String command, long timeoutMs) {
        String p;
        synchronized (RootShell.class) {
            p = suPath;
        }
        if (p == null) {
            return new Result(-2, "root not available (su was not discovered)", false);
        }
        return runArgv(new String[]{p, "-c", command}, timeoutMs);
    }

    /**
     * Runs a shell command and additionally streams 'data' to its stdin.
     * Used for writing APK asset payloads to /data/local/tmp/q3a without needing
     * root to read the app's private directory.
     */
    static Result stream(String command, InputStream data, long timeoutMs) {
        String p;
        synchronized (RootShell.class) {
            p = suPath;
        }
        if (p == null) {
            return new Result(-2, "root not available (su was not discovered)", false);
        }

        ProcessBuilder pb = new ProcessBuilder(p, "-c", command);
        pb.redirectErrorStream(true);
        Process proc;
        try {
            proc = pb.start();
        } catch (IOException e) {
            return new Result(-1, "cannot start su: " + e, false);
        }

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buf = new byte[8192];
                try (InputStream is = proc.getInputStream()) {
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        synchronized (out) {
                            out.write(buf, 0, n);
                        }
                    }
                } catch (IOException ignored) {
                }
            }
        }, "gate4-su-reader");
        reader.setDaemon(true);
        reader.start();

        String streamError = null;
        try (OutputStream os = proc.getOutputStream()) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = data.read(buf)) > 0) {
                os.write(buf, 0, n);
            }
            os.flush();
        } catch (IOException e) {
            streamError = e.toString();
        }

        boolean done = false;
        try {
            done = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!done) {
            try {
                proc.destroyForcibly();
            } catch (Throwable ignored) {
            }
        }
        try {
            reader.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        String text;
        synchronized (out) {
            text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
        if (streamError != null) {
            text = text + "\n[stream-io] " + streamError;
        }
        return new Result(done ? proc.exitValue() : -9, text, !done);
    }

    private static Result runArgv(String[] argv, long timeoutMs) {
        ProcessBuilder pb = new ProcessBuilder(argv);
        pb.redirectErrorStream(true);
        Process proc;
        try {
            proc = pb.start();
        } catch (IOException e) {
            return new Result(-1, "cannot start " + argv[0] + ": " + e, false);
        }

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buf = new byte[8192];
                try (InputStream is = proc.getInputStream()) {
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        synchronized (out) {
                            out.write(buf, 0, n);
                        }
                    }
                } catch (IOException ignored) {
                }
            }
        }, "gate4-su-reader");
        reader.setDaemon(true);
        reader.start();

        try {
            proc.getOutputStream().close();
        } catch (IOException ignored) {
        }

        boolean done = false;
        try {
            done = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!done) {
            try {
                proc.destroyForcibly();
            } catch (Throwable ignored) {
            }
        }
        try {
            reader.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        String text;
        synchronized (out) {
            text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
        return new Result(done ? proc.exitValue() : -9, text, !done);
    }
}
