package com.freeslide;

import android.os.Handler;
import android.os.Looper;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/** What happened, as it happens: one place the screen, the overlay and the log all read. */
public final class Journal {

    public enum State { IDLE, RUNNING, WAITING, PAUSED, DONE, FAILED, STOPPED }

    private static final int KEEP = 400;
    private static final Deque<String> LINES = new ArrayDeque<>();
    /** The conversation: what he said, what the agent said it is doing, what happened. */
    private static final Deque<String> CHAT = new ArrayDeque<>();
    private static final List<Runnable> LISTENERS = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final SimpleDateFormat CLOCK = new SimpleDateFormat("HH:mm:ss", Locale.US);

    public static volatile State state = State.IDLE;
    public static volatile String status = "Nothing running.";
    public static volatile String plan = "";
    public static volatile String model = "";
    public static volatile int step = 0;
    public static volatile int maxStep = 0;

    public static void line(String s) {
        String stamp;
        synchronized (CLOCK) {
            stamp = CLOCK.format(new Date());
        }
        synchronized (LINES) {
            LINES.addLast(stamp + "  " + s);
            while (LINES.size() > KEEP) LINES.removeFirst();
        }
        fire();
    }

    public static void said(String s) {
        synchronized (CHAT) {
            CHAT.addLast(s);
            while (CHAT.size() > 300) CHAT.removeFirst();
        }
        fire();
    }

    public static List<String> chat(int n) {
        ArrayList<String> out = new ArrayList<>();
        synchronized (CHAT) {
            int skip = Math.max(0, CHAT.size() - n);
            int i = 0;
            for (String s : CHAT) {
                if (i++ >= skip) out.add(s);
            }
        }
        return out;
    }

    public static List<String> tail(int n) {
        ArrayList<String> out = new ArrayList<>();
        synchronized (LINES) {
            int skip = Math.max(0, LINES.size() - n);
            int i = 0;
            for (String s : LINES) {
                if (i++ >= skip) out.add(s);
            }
        }
        return out;
    }

    public static void clear() {
        synchronized (LINES) {
            LINES.clear();
        }
        synchronized (CHAT) {
            CHAT.clear();
        }
        step = 0;
        maxStep = 0;
        plan = "";
        fire();
    }

    public static void setState(State s, String text) {
        state = s;
        if (text != null) status = text;
        fire();
    }

    public static void addListener(Runnable r) {
        synchronized (LISTENERS) {
            LISTENERS.add(r);
        }
    }

    public static void removeListener(Runnable r) {
        synchronized (LISTENERS) {
            LISTENERS.remove(r);
        }
    }

    private static void fire() {
        MAIN.post(() -> {
            List<Runnable> copy;
            synchronized (LISTENERS) {
                copy = new ArrayList<>(LISTENERS);
            }
            for (Runnable r : copy) {
                try {
                    r.run();
                } catch (Throwable ignored) {
                }
            }
        });
    }
}
