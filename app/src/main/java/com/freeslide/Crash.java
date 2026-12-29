package com.freeslide;

import android.content.Context;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/**
 * Keeps the last crash where the app can show it. Android reports an accessibility service that
 * threw while connecting as "This service is malfunctioning", which says nothing about why, so the
 * app records the exception itself and prints it on the setup card.
 */
public final class Crash {

    private static final String FILE = "last-crash.txt";
    private static final int KEEP = 3000;

    private static volatile boolean installed = false;

    /** One writer, so a crash inside a crash cannot interleave two half-written files. */
    private static final java.util.concurrent.ExecutorService IO =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "crash-write");
                t.setDaemon(true);
                return t;
            });

    public static void install(Context c) {
        if (installed || c == null) return;
        installed = true;
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            boolean onMain = t == Looper.getMainLooper().getThread();
            try {
                write(app, e);
            } catch (Throwable ignored) {
            }
            if (onMain) {
                // A broken main thread is a real crash, and it is handed on the way Android expects.
                if (previous != null) previous.uncaughtException(t, e);
            } else {
                // Every other thread runs inside the same process as the screen reader. Letting
                // Android kill the process here is what makes it show the service as malfunctioning
                // and switch it off, so the failed thread ends and the rest keeps running.
                Journal.line("thread " + t.getName() + " died: " + firstLine(e));
            }
        });
    }

    /** Records an exception off the main thread: a disk write never belongs in a callback. */
    public static void recordAsync(Context c, Throwable e) {
        if (c == null || e == null) return;
        try {
            final Context app = c.getApplicationContext();
            IO.execute(() -> {
                try {
                    write(app, e);
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Records an exception that was caught, without letting it go. */
    public static void record(Context c, Throwable e) {
        if (c == null || e == null) return;
        try {
            write(c.getApplicationContext(), e);
        } catch (Throwable ignored) {
        }
    }

    private static void write(Context app, Throwable e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        String text = sw.toString();
        if (text.length() > KEEP) text = text.substring(0, KEEP);
        File f = new File(app.getFilesDir(), FILE);
        try (FileOutputStream out = new FileOutputStream(f, false)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
        }
        Journal.line("crash: " + firstLine(e));
    }

    /** The whole trace, so a failure in the journal says where it came from and not just its class. */
    public static String stack(Throwable e) {
        if (e == null) return "no exception";
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String all = sw.toString();
            return all.length() > 4000 ? all.substring(0, 4000) + "\n... (cut)" : all;
        } catch (Throwable t) {
            return e.getClass().getSimpleName() + ": the trace could not be printed";
        }
    }

    public static String firstLine(Throwable e) {
        if (e == null) return "";
        StackTraceElement[] st = e.getStackTrace();
        String where = st != null && st.length > 0 ? " at " + st[0] : "";
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()) + where;
    }

    /** The last crash, trimmed to something that fits on the card. Empty when there is none. */
    public static String last(Context c) {
        if (c == null) return "";
        File f = new File(c.getApplicationContext().getFilesDir(), FILE);
        if (!f.exists()) return "";
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(f), StandardCharsets.UTF_8))) {
            String first = r.readLine();
            if (first == null) return "";
            return first.length() > 160 ? first.substring(0, 160) : first;
        } catch (Throwable t) {
            return "";
        }
    }

    public static void clear(Context c) {
        if (c == null) return;
        try {
            new File(c.getApplicationContext().getFilesDir(), FILE).delete();
        } catch (Throwable ignored) {
        }
    }
}
