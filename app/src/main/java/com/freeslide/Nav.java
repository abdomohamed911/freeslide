package com.freeslide;

/**
 * Leaving a screen that is not the task's.
 *
 * A run starts on this app's own screen, because that is where the owner typed the goal, and the app
 * correctly refuses to press things there: its chat is data, not controls. But refusing was all it did.
 * On the owner's phone the agent sat on its own screen, was told "this is Freeslide's own screen" for every
 * attempt, apologised, and never got out. Back and Recents were refused as well as taps, so the phone's own
 * navigation was unavailable from the one screen that needs it most.
 *
 * Two answers, and neither is a retry of the failed action:
 *
 * - Navigation is legal from anywhere. Back, Home and Recents belong to the phone, not to this app, and are
 *   allowed from our own screen exactly as they are from any other.
 * - A run that is on our own screen and tries anything else is taken home first, once, and told that it
 *   happened. Home is the known way out of a known state, so the next step reads a real app screen instead
 *   of the chat.
 *
 * Plain Java, so the tests run without a phone.
 */
public final class Nav {

    private Nav() {
    }

    /** True when this command is the phone's own navigation rather than something on the screen. */
    public static boolean navigation(String cmd, String arg) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(java.util.Locale.ROOT);
        String a = arg == null ? "" : arg.trim().toLowerCase(java.util.Locale.ROOT);
        if (c.equals("home") || c.equals("back") || c.equals("recents")) return true;
        if (!c.equals("key")) return false;
        return a.equals("home") || a.equals("back") || a.equals("recents") || a.equals("app_switch");
    }

    /** True when the gate refused this because the phone would not name the app in front. */
    public static boolean unknownRefusal(String reason) {
        return reason != null && reason.startsWith("hard:the app in front is unknown");
    }

    /** True when the refusal is about a screen nothing may be pressed on: ours, or one that cannot be named. */
    public static boolean unpressableRefusal(String reason) {
        return ownScreenRefusal(reason) || unknownRefusal(reason);
    }

    /** True when the gate refused this because the screen in front is this app's own. */
    public static boolean ownScreenRefusal(String reason) {
        return reason != null && reason.startsWith("hard:this is Freeslide's own screen");
    }

    /**
     * True when the app should take the phone home before answering the model: the refusal was about our own
     * screen, and the action was not itself navigation.
     */
    public static boolean shouldGoHome(String reason, String cmd, String arg) {
        return shouldGoHome(reason, cmd, arg, true, 10000);
    }

    /**
     * The same decision, with the two things that make it safe to move the phone on our own.
     *
     * Sending the phone home is a visible act on the owner's device, so one reading of "our screen" is not
     * enough to act on: right after an app is opened, or while a transition is running, the windows can report
     * this app as active for a moment. Acting on that would yank him to the launcher mid-task. So the screen
     * has to have read as ours twice in a row, and the last action must not have been a moment ago.
     */
    public static boolean shouldGoHome(String reason, String cmd, String arg, boolean stableOwn,
                                       long sinceLastActionMs) {
        // A screen that cannot be named is as unpressable as our own: the resumed run that sat on "no application
        // window answered yet" for four minutes was this case, and it was refused on every step without ever being
        // given the one move that is always legal.
        if (!unpressableRefusal(reason)) return false;
        if (navigation(cmd, arg)) return false;
        if (!stableOwn) return false;
        return sinceLastActionMs >= SETTLE_MS;
    }

    /** How long after an action the windows are still allowed to be settling. */
    public static final long SETTLE_MS = 800;

    /** What the model is told after the app took the phone home from a screen it could not name. */
    public static String wentHomeUnknown(String cmd) {
        String what = cmd == null || cmd.trim().isEmpty() ? "that" : cmd.trim();
        return "The phone would not name the app in front, so nothing could be pressed safely. I went home before "
                + "running " + what + ": the phone is on the home screen now. Open the app the task is about and read "
                + "the screen";
    }

    /** What the model is told after the app took the phone home on its own. */
    public static String wentHome(String cmd) {
        String what = cmd == null || cmd.trim().isEmpty() ? "that" : cmd.trim();
        return "I left Freeslide's own screen and went home before running " + what
                + ", because that screen holds the chat and nothing on it is pressed. "
                + "The phone is on the home screen now: open the app the task is about and read the screen";
    }
}
