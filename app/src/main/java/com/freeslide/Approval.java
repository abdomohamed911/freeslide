package com.freeslide;

/**
 * When his yes still applies.
 *
 * A yes is for one action, on one screen, in one task. If the screen changed or the task changed while the
 * question was on screen, the answer was about something that is no longer there, and running the action
 * anyway is the app deciding for him. So an approval carries the fingerprint of the screen and the task it
 * was asked on, and it stops being valid the moment either moves, or when it is simply too old.
 */
public final class Approval {

    /** An approval older than this is not used, however still the screen is. */
    public static final long MAX_AGE_MS = 60_000;

    private Approval() {
    }

    public static boolean valid(String stampedScreen, String nowScreen, String stampedTask, String nowTask,
                                long stampedAtMs, long nowMs, long maxAgeMs) {
        return valid(stampedScreen, nowScreen, stampedTask, nowTask, 0, 0, stampedAtMs, nowMs, maxAgeMs);
    }

    /**
     * The same rule with the observation it was asked on. An approval belongs to the exact reading the
     * question was shown for: a newer reading is a different screen even when its fingerprint matches.
     */
    public static boolean valid(String stampedScreen, String nowScreen, String stampedTask, String nowTask,
                                long stampedObservation, long nowObservation,
                                long stampedAtMs, long nowMs, long maxAgeMs) {
        if (stampedObservation > 0 && stampedObservation != nowObservation) return false;
        String s = stampedScreen == null ? "" : stampedScreen.trim();
        if (s.isEmpty()) return false;
        String now = nowScreen == null ? "" : nowScreen.trim();
        if (!s.equals(now)) return false;
        String t1 = stampedTask == null ? "" : stampedTask.trim();
        String t2 = nowTask == null ? "" : nowTask.trim();
        if (!t1.equals(t2)) return false;
        long age = nowMs - stampedAtMs;
        return age >= 0 && age <= maxAgeMs;
    }
}
