package com.freeslide;

/**
 * A run waiting on a dialog the phone is showing, with the run still alive.
 *
 * The defect this replaces: a dialog was treated as a dead end. Three looks at the same prompt stopped the run, so a
 * screen-capture consent that was up for fifteen seconds ended the task before its first step, and the next send read
 * "picked up a run that stopped at step 0" with no reason anywhere on the phone. A dialog does not stop a run: the
 * answer is the owner's, the run is waiting for it, so the run parks, looks once a second, and carries on from the same
 * step when the answer comes. Only a ceiling ends it, and that ceiling is said out loud.
 *
 * Plain Java, so the waiting is tested without a phone.
 */
public final class Park {

    private Park() {
    }

    /**
     * How often a parked run looks at the screen. A person answering a dialog takes seconds, not milliseconds, and a
     * tighter loop would wake the CPU for nothing.
     */
    public static final long LOOK_MS = 1000L;

    /** How long one dialog may hold a run before the run gives up and says so. */
    public static final long CEILING_MS = 300000L;

    public static int ceilingMinutes() {
        return (int) (CEILING_MS / 60000L);
    }

    /** True while the answer may still come, so the run keeps waiting instead of stopping. */
    public static boolean stillWaiting(long waitedMs) {
        return waitedMs >= 0L && waitedMs < CEILING_MS;
    }

    /** What the journal says when the run starts waiting, so the wait is a fact on the record. */
    public static String began(String permission) {
        return "the run is waiting, not stopping, while " + what(permission) + " is answered";
    }

    /** What the journal says when the answer arrives. */
    public static String answered(String permission) {
        return "the dialog about " + what(permission) + " was answered, so the run carries on from the same step";
    }

    /** What the owner is told when the ceiling passes with the dialog still there. */
    public static String tooLong(String permission) {
        return "I waited " + ceilingMinutes() + " minutes for an answer about " + what(permission)
                + " and the dialog is still on the screen, so I stopped rather than press it for you. "
                + "Answer it, then send the task again.";
    }

    private static String what(String permission) {
        return permission == null || permission.isEmpty() ? "a dialog" : permission;
    }
}
