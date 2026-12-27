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
    private static final List<Runnable> LISTENERS = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final SimpleDateFormat CLOCK = new SimpleDateFormat("HH:mm:ss", Locale.US);

    public static volatile State state = State.IDLE;
    public static volatile String status = "Nothing running.";
    public static volatile String plan = "";
    public static volatile String model = "";
    /** The last raw answer of the model, kept whole so it can be copied out of Logs. */
    public static volatile String lastReply = "";
    /** The instructions the first step of the last run was given. */
    public static volatile String systemPrompt = "";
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

    /** Which chat a line belongs to: the running task's own chat, otherwise the one on screen. */
    public static String targetChat() {
        String run = Runner.runningChat();
        if (run != null && !run.isEmpty()) return run;
        return Chats.openId();
    }

    /** Adds a line to the chat it belongs to. The prefix says who said it. */
    public static void said(String s) {
        add(targetChat(), s);
    }

    /** Adds a line to one chat, whichever chat is on screen. */
    public static void said(String chatId, String s) {
        add(chatId, s);
    }

    private static void add(String chatId, String s) {
        if (s == null) return;
        String who = "agent";
        String body = s.trim();
        if (body.startsWith("You: ")) {
            who = "you";
            body = body.substring(5);
        } else if (body.startsWith("Agent: ")) {
            body = body.substring(7);
        } else if (body.startsWith("Plan: ")) {
            who = "step";
            body = body.substring(6);
        } else if (body.startsWith("Done: ")) {
            body = body.substring(6);
        } else if (body.startsWith("Stopped: ")) {
            body = body.substring(9);
        }
        Chats.add(chatId, who, body);
        fire();
    }

    public static List<Chats.Msg> chat(int n) {
        return Chats.last(Chats.openId(), n);
    }

    public static List<Chats.Msg> chat(String chatId, int n) {
        return Chats.last(chatId, n);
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
