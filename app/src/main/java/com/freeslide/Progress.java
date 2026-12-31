package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * How long an answer may take, and what has actually happened so far.
 *
 * One answer gets 45 seconds in total and 20 seconds per call, and every step recorded here is a step
 * that really ran, with the time it happened. Nothing in this class invents a step: a caller that does
 * not call step() has nothing to show.
 *
 * The clock is passed in rather than read, so a test can drive it without waiting.
 *
 * Plain Java, no Android.
 */
public final class Progress {

    /** The whole answer, from send to the last word. */
    public static final long TOTAL_MS = 45000;
    /** One call: connect plus read. */
    public static final long CALL_MS = 20000;

    /** One thing that really happened, and when. */
    public static final class Step {
        public final String name;
        public final String detail;
        public final long atMs;

        Step(String name, String detail, long atMs) {
            this.name = name;
            this.detail = detail == null ? "" : detail;
            this.atMs = atMs;
        }

        /** "Searching the web: Barcelona last match" */
        public String line() {
            return detail.isEmpty() ? name : name + ": " + detail;
        }
    }

    private final long startMs;
    private final List<Step> steps = new ArrayList<>();
    private String current = "Thinking";

    public Progress(long startMs) {
        this.startMs = startMs;
    }

    /** Records a step that really happened, and makes it the one on screen. */
    public synchronized void step(String name, String detail, long nowMs) {
        if (name == null || name.trim().isEmpty()) return;
        steps.add(new Step(name.trim(), detail, Math.max(0L, nowMs - startMs)));
        current = name.trim();
    }

    public synchronized String current() {
        return current;
    }

    public synchronized List<Step> steps() {
        return new ArrayList<>(steps);
    }

    public synchronized long elapsed(long nowMs) {
        return Math.max(0L, nowMs - startMs);
    }

    /** What is left of the 45 seconds, never below zero. */
    public synchronized long remaining(long nowMs) {
        return Math.max(0L, TOTAL_MS - elapsed(nowMs));
    }

    /**
     * The timeout for the next call: 20 seconds, or what is left of the 45 when that is less.
     * Zero means stop now: there is no time left to start anything.
     */
    public synchronized long callTimeout(long nowMs) {
        long left = remaining(nowMs);
        if (left <= 0) return 0L;
        return Math.min(CALL_MS, left);
    }

    public synchronized boolean expired(long nowMs) {
        return remaining(nowMs) <= 0;
    }

    /** "Worked for 6s", for the line the steps collapse into. */
    public synchronized String summary(long nowMs) {
        long s = Math.max(0L, elapsed(nowMs) / 1000L);
        if (s < 60) return "Worked for " + s + "s";
        return "Worked for " + (s / 60) + "m " + (s % 60) + "s";
    }

    /** The steps as lines, for the sheet that opens when the summary is tapped. */
    public synchronized String details(long nowMs) {
        StringBuilder sb = new StringBuilder();
        for (Step s : steps) {
            sb.append((s.atMs / 1000L)).append("s  ").append(s.line()).append('\n');
        }
        if (steps.isEmpty()) sb.append("Nothing ran yet.\n");
        sb.append(summary(nowMs));
        return sb.toString();
    }
}
