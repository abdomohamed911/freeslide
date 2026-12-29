package com.freeslide;

/**
 * How long the cursor takes to show where it is going before the action runs.
 *
 * It changes that one delay and nothing else: the gesture path, the safety gate, the approval and the
 * verification are the same at every speed. Deliberate is for watching it work, Fast is for a task that
 * already knows the way.
 */
public final class Speeds {

    public static final int DELIBERATE = 0;
    public static final int BALANCED = 1;
    public static final int FAST = 2;

    private Speeds() {
    }

    /** The approach time in milliseconds. Anything unknown is Balanced. */
    public static int approachMs(int speed) {
        switch (speed) {
            case DELIBERATE:
                return 500;
            case FAST:
                return 80;
            case BALANCED:
            default:
                return 220;
        }
    }

    public static String label(int speed) {
        switch (speed) {
            case DELIBERATE:
                return "Deliberate";
            case FAST:
                return "Fast";
            case BALANCED:
            default:
                return "Balanced";
        }
    }

    /** The next speed when the row is pressed: Deliberate, Balanced, Fast, then round again. */
    public static int next(int speed) {
        switch (speed) {
            case DELIBERATE:
                return BALANCED;
            case BALANCED:
                return FAST;
            default:
                return DELIBERATE;
        }
    }

    /** What the settings row says. */
    public static String line(int speed) {
        return label(speed) + ": the cursor takes " + approachMs(speed) + " ms to reach the control before "
                + "the action runs. It changes nothing else";
    }
}
