package com.freeslide;

/**
 * The rules about observations, as plain Java so they can be tested without a phone.
 *
 * Two questions live here, and both were answered wrongly before:
 *
 * 1. Is a new reading of the screen needed at all? Android tells us when the screen changes: every
 *    accessibility event bumps a clock. If nothing has arrived since the last reading, the screen is the
 *    same screen, so the reading stands and there is nothing to re-read or re-send. This is also what
 *    keeps element numbers valid: a re-read that nothing asked for is what made every press look stale.
 *
 * 2. Is the list a command was built from still the list on the phone? Not "was the screen read again",
 *    which happens on every command, but "does the current list fingerprint match the one the command
 *    came from". A command built from an older list is refused, whatever the reading counter says.
 */
public final class Observe {

    /** How long a reading can stand in for a new one when nothing has happened on screen. */
    public static final long REUSE_MS = 5000;

    /** Below this many labelled elements, the tree is too thin to act from and a picture is taken. */
    public static final int THIN_LABELS = 5;

    private Observe() {
    }

    /**
     * True when the last reading is still the screen, so nothing needs reading again.
     *
     * @param lastReadAtMs  when the last reading was taken, wall clock, 0 when there is none
     * @param lastEventAtMs when the last accessibility event arrived, wall clock
     * @param nowMs         now, wall clock
     */
    public static boolean reuse(long lastReadAtMs, long lastEventAtMs, long nowMs) {
        if (lastReadAtMs <= 0) return false;
        long age = nowMs - lastReadAtMs;
        // A clock that went backwards is not evidence of anything, so read again.
        if (age < 0) return false;
        if (age > REUSE_MS) return false;
        // An event after the read means something on the screen moved, even if it moved back.
        return lastEventAtMs <= lastReadAtMs;
    }

    /** True when the list this command was built from is no longer the list on the phone. */
    public static boolean outdated(String promptFingerprint, String nowFingerprint) {
        if (promptFingerprint == null || promptFingerprint.isEmpty()) return true;
        return !promptFingerprint.equals(nowFingerprint);
    }

    /**
     * True when the command names something the model saw in a list: an element by number, or a point it
     * read off one. These are the commands that must be refused when the list has moved on. Everything
     * else (open an app, scroll, a key, wait, type into the field that already has focus) does not
     * depend on the list, so it is never refused for being old.
     */
    public static boolean fromList(String cmd) {
        if (cmd == null) return false;
        switch (cmd.toLowerCase(java.util.Locale.ROOT)) {
            case "press":
            case "long":
            case "tap":
            case "swipe":
            case "drag":
                return true;
            default:
                return false;
        }
    }

    /**
     * True when the tree gave too few words to act from, so a picture with the numbers drawn on it is
     * worth taking. A screen with nothing on it, or one whose controls are icons with no description,
     * is exactly the screen a list cannot describe.
     */
    public static boolean needsPicture(int labelled, int elements) {
        return labelled < THIN_LABELS;
    }

    /** The line the model reads when the screen has not changed since the last step. */
    public static String unchangedLine(long observationId, long ageMs) {
        return "the screen has not changed since observation #" + observationId + " (" + ageMs
                + " ms ago): the numbered list above is still the list on the phone, so the same numbers "
                + "still point at the same controls";
    }
}
