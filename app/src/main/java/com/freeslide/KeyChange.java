package com.freeslide;

/**
 * What a change to the provider key does to the rest of the app's state.
 *
 * A billing declaration is a statement about one key on one project on one endpoint, so it does not
 * survive a change to any of them. Two things have to be true and used to be wrong:
 *
 * - A key that did not actually change must not void the declaration. Saving the settings screen, or
 *   typing the same key again, used to reset it, and the owner then had to declare it again for no
 *   reason.
 * - A key that did change must close a running voice session at once, whether or not a declaration was
 *   there to reset, because the open socket is still authenticated with the old key.
 *
 * The decision is here, as a plain function, so both cases are tested. Prefs applies it.
 */
public final class KeyChange {

    /** What to do about one change. */
    public static final class Plan {
        /** True when the effective value is different from what it was. */
        public final boolean changed;
        /** True when the billing declaration must go back to Unknown. */
        public final boolean resetTier;
        /** True when an open voice session must be closed now. */
        public final boolean closeLive;
        /** A plain reason for the journal. */
        public final String why;

        Plan(boolean changed, boolean resetTier, boolean closeLive, String why) {
            this.changed = changed;
            this.resetTier = resetTier;
            this.closeLive = closeLive;
            this.why = why;
        }
    }

    private KeyChange() {
    }

    /** Two values are the same when they are the same after trimming; an absent value is empty. */
    public static boolean same(String before, String after) {
        return norm(before).equals(norm(after));
    }

    static String norm(String v) {
        return v == null ? "" : v.trim();
    }

    /**
     * The plan for a key change.
     *
     * @param declared   whether a billing tier other than Unknown is currently declared
     * @param liveActive whether a voice session is open right now
     */
    public static Plan plan(String before, String after, boolean declared, boolean liveActive) {
        if (same(before, after)) {
            // Nothing changed, so nothing is voided and nothing is closed. This is the case that used
            // to reset a declaration the owner had already made.
            return new Plan(false, false, false, "the key did not change");
        }
        String why = norm(before).isEmpty() ? "a key was set" : "the key changed";
        if (liveActive) why = why + ", and the open voice session was closed";
        return new Plan(true, true, true, why);
    }

    /** The plan for a change to the provider or the endpoint, which voids a declaration the same way. */
    public static Plan forSetting(String before, String after, String what) {
        if (same(before, after)) return new Plan(false, false, false, "the " + what + " did not change");
        return new Plan(true, true, true, "the " + what + " changed");
    }
}
