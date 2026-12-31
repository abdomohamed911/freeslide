package com.freeslide;

/**
 * One deadline for one answer, and the timeouts that follow from it.
 *
 * The answer used to have a 45 second ceiling that reached nothing: the model call kept its own 100
 * second read timeout, the search had none, and the owner waited a minute and twelve seconds. Every
 * call on the answer path now asks this class what it may take, and zero means do not start.
 *
 * Plain Java, no Android.
 */
public final class Deadline {

    /** The whole answer, from send to the last word. */
    public static final long ANSWER_MS = 45000;

    private Deadline() {
    }

    /** What is left, never below zero. */
    public static long left(long endMs, long nowMs) {
        if (endMs <= 0) return -1;
        return Math.max(0L, endMs - nowMs);
    }

    /** Whether there is no time left to start anything. */
    public static boolean expired(long endMs, long nowMs) {
        return endMs > 0 && nowMs >= endMs;
    }

    /**
     * The timeout for one call: its own fallback when no deadline was set, otherwise what is left,
     * and never less than half a second so a request that starts is not doomed by rounding.
     */
    public static int budget(long endMs, long nowMs, int fallbackMs) {
        if (endMs <= 0) return fallbackMs;
        long l = left(endMs, nowMs);
        if (l <= 0) return 0;
        return (int) Math.max(500L, Math.min(fallbackMs, l));
    }
}
