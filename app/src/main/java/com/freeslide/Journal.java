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

    public enum State { IDLE, RUNNING, WAITING, PAUSED, DONE, FAILED, STOPPED, INTERRUPTED }

    private static final int KEEP = 400;
    private static final Deque<String> LINES = new ArrayDeque<>();
    private static final List<Runnable> LISTENERS = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final SimpleDateFormat CLOCK = new SimpleDateFormat("HH:mm:ss", Locale.US);

    public static volatile State state = State.IDLE;

    /**
     * The authoritative state a run is in. Every surface reads this, and the dispatcher refuses to act unless it is
     * AUTONOMOUS. `state` above stays as the view's own word for the same thing, mapped in setState.
     */
    public static volatile AgentState.S agent = AgentState.S.AUTONOMOUS;

    /** Move to a new state, with the reason and the evidence, and log the transition. */
    public static void agent(AgentState.S to, AgentState.Event event, String reason, String evidence) {
        AgentState.S from = agent;
        AgentState.S next = AgentState.next(from, event);
        if (next == null) {
            line("state: " + (event == null ? "?" : event.name().toLowerCase(java.util.Locale.ROOT))
                    + " is not allowed from " + from.name() + ", so nothing changed");
            return;
        }
        agent = next;
        line(AgentState.line(from, next, event, reason, taskId(), evidence));
        fire();
    }

    private static String taskId() {
        try {
            return Actions.taskId;
        } catch (Throwable t) {
            return "";
        }
    }
    /**
     * The line that belongs to the moment before a run starts.
     *
     * A goal is read as a task or a question by a model call, which on the fallback chain can take forty seconds, and
     * the run clears this journal when it starts. A dialog in front during that wait then left no line at all, so the
     * row looked like an app that had done nothing. This is carried across the clear and written as the run's first
     * line.
     */
    public static volatile String beforeRun = "";

    public static volatile String status = "Nothing running.";
    public static volatile String plan = "";
    public static volatile String model = "";
    /** The last raw answer of the model, kept whole so it can be copied out of Logs. */
    public static volatile String lastReply = "";
    /** The instructions the first step of the last run was given. */
    public static volatile String systemPrompt = "";
    public static volatile int step = 0;
    public static volatile int maxStep = 0;

    /** Where the lines are also kept on disk, so a log outlives the app and can be sent on. */
    private static volatile java.io.File FILE;
    private static final java.util.concurrent.ExecutorService WRITER =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "journal-file");
                t.setDaemon(true);
                return t;
            });

    /** Called from Prefs.init, which every screen and service goes through. */
    public static void init(android.content.Context c) {
        if (FILE != null || c == null) return;
        try {
            FILE = new java.io.File(c.getFilesDir(), "journal.txt");
        } catch (Throwable ignored) {
        }
    }

    /** How many actions ended each way in this run: counted, not inferred from prose. */
    private static final java.util.LinkedHashMap<String, Integer> OUTCOMES = new java.util.LinkedHashMap<>();

    public static synchronized void outcome(String cmd, String kind) {
        OUTCOMES.merge(kind, 1, Integer::sum);
    }

    public static synchronized String outcomeLine() {
        if (OUTCOMES.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> e : OUTCOMES.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getKey()).append(' ').append(e.getValue());
        }
        return sb.toString();
    }

    public static synchronized void clearOutcomes() {
        OUTCOMES.clear();
    }

    public static void line(String s) {
        String stamp;
        synchronized (CLOCK) {
            stamp = CLOCK.format(new Date());
        }
        final String row = stamp + "  " + s;
        synchronized (LINES) {
            LINES.addLast(row);
            while (LINES.size() > KEEP) LINES.removeFirst();
        }
        write(row);
        fire();
    }

    /**
     * Appends one line to the log file off the main thread. The file is cut back to the lines still in
     * memory when it grows past a quarter of a megabyte, so it never fills the phone.
     */
    private static void write(final String row) {
        final java.io.File f = FILE;
        if (f == null) return;
        try {
            WRITER.execute(() -> {
                try {
                    if (f.length() > 400_000L) {
                        // Keep the end of the file itself, cut at a whole line, with a marker saying
                        // older lines were dropped. Cutting back to what is in memory loses exactly
                        // the lines worth reading when the log is full of one repeated line.
                        byte[] all = java.nio.file.Files.readAllBytes(f.toPath());
                        byte[] kept = Tail.keep(all, 200_000);
                        try (java.io.FileOutputStream out = new java.io.FileOutputStream(f, false)) {
                            out.write(kept);
                        }
                        return;
                    }
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(f, true)) {
                        out.write((row + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** A page of the log, counted from the newest line: 0 is the last page, 1 the one before it. */
    public static java.util.List<String> page(int fromNewest, int count) {
        java.util.List<String> all = tailAll();
        int end = Math.max(0, all.size() - Math.max(0, fromNewest) * Math.max(1, count));
        int start = Math.max(0, end - Math.max(1, count));
        return new java.util.ArrayList<>(all.subList(start, end));
    }

    /** How many pages of this size the log holds. */
    public static int pages(int count) {
        int n = tailAll().size();
        int size = Math.max(1, count);
        return Math.max(1, (n + size - 1) / size);
    }

    /** Every line still kept, for an export. The screen shows a window of these; a file holds all of them. */
    public static java.util.List<String> tailAll() {
        synchronized (LINES) {
            return new java.util.ArrayList<>(LINES);
        }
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
        // One authoritative state behind the view's word: a done card is a verified run, a waiting card is a run
        // waiting on a person, and anything else is a run that may act.
        if (s == State.DONE) agent = AgentState.S.VERIFIED_COMPLETE;
        else if (s == State.WAITING) agent = AgentState.S.WAITING_FOR_SYSTEM_OR_USER;
        else agent = AgentState.S.AUTONOMOUS;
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
