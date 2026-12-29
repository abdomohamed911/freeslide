package com.freeslide;

/**
 * Best-effort detection that the owner has taken the phone back.
 *
 * The app cannot see fingers: an accessibility service sees the tree, not touches. What it can see is
 * how busy the screen is while it is doing nothing itself. If the screen keeps changing with no action
 * from the app, someone else is using the phone, and continuing to press things under their hands is how
 * a task fights the person holding it.
 *
 * So this is a guess, and it is treated as one: a busy screen with no action of ours for a few seconds
 * pauses the run and says so, and the owner resumes with one press. A quiet screen never pauses anything,
 * and the rule is deliberately conservative because a false pause costs one tap while a missed takeover
 * costs him a fight with his own phone.
 *
 * Plain Java, so the rule is tested without a phone.
 */
public final class Takeover {

    /** How much screen activity, with nothing of ours running, counts as someone else using it. */
    public static final int EVENTS = 30;

    /** And for how long our own hands have been off it. */
    public static final long QUIET_MS = 2500;

    private Takeover() {
    }

    /**
     * @param events          accessibility events since our last action
     * @param msSinceAction   how long since our last action, or since the step began
     * @param alreadyPaused   true when the run is already paused, so it is not paused twice
     */
    public static boolean detected(int events, long msSinceAction, boolean alreadyPaused) {
        if (alreadyPaused) return false;
        if (msSinceAction < QUIET_MS) return false;
        return events >= EVENTS;
    }

    /** The line he sees, and the line the journal keeps. */
    public static String line() {
        return "you took over the phone, so I paused. Press Resume when you want me to carry on";
    }
}
