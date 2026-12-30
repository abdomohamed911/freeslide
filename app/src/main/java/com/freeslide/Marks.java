package com.freeslide;

/**
 * The mark drawn at the point the gesture used, and how far along it is.
 *
 * One mark at a time, always at the same point, and always decided by the state the action is really in:
 * a ripple while it travels, a ring while a long press is held, a tick only when the action is verified,
 * a cross only when it failed. A failure can never be drawn as a tick, and a tick never lingers where a
 * cross belongs, because the mark is a function of the state and not a memory of the last one.
 *
 * Plain Java, no Android, so the rule is tested.
 */
public final class Marks {

    public enum Kind { NONE, RIPPLE, RING, CHECK, CROSS }

    /** How long a mark lives once the action has finished. */
    public static final long LIFE_MS = 900;
    /** How long a ripple takes to open. */
    public static final long RIPPLE_MS = 220;

    private Marks() {
    }

    /**
     * The mark for a state. The names are the cursor's own: PLANNED, EXECUTING, VERIFIED, FAILED,
     * CANCELLED.
     */
    public static Kind forState(String state, boolean longPress) {
        String s = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
        switch (s) {
            case "VERIFIED":
                return Kind.CHECK;
            case "FAILED":
                return Kind.CROSS;
            case "CANCELLED":
                return Kind.NONE;
            case "EXECUTING":
                return longPress ? Kind.RING : Kind.RIPPLE;
            case "PLANNED":
                return Kind.RIPPLE;
            default:
                return Kind.NONE;
        }
    }

    /** How open the mark is, 0 to 1, from how long it has been on screen. */
    public static float openness(long elapsedMs) {
        if (elapsedMs <= 0) return 0f;
        if (elapsedMs >= RIPPLE_MS) return 1f;
        return elapsedMs / (float) RIPPLE_MS;
    }

    /** How visible the mark is: full while it is young, gone once its life is over. */
    public static float alpha(long elapsedMs) {
        if (elapsedMs < 0) return 0f;
        if (elapsedMs <= LIFE_MS / 2) return 1f;
        if (elapsedMs >= LIFE_MS) return 0f;
        return 1f - ((elapsedMs - LIFE_MS / 2f) / (LIFE_MS / 2f));
    }

    /** A long press is a hold, not a tap: the ring is drawn for these commands only. */
    public static boolean isLongPress(String cmd) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(java.util.Locale.ROOT);
        return c.equals("long") || c.equals("drag");
    }
}
