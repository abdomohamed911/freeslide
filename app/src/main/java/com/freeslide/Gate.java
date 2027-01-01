package com.freeslide;

import java.util.Locale;

/**
 * What may be done from the screen that is in front.
 *
 * A run starts on this app's own screen, because that is where the owner typed the goal. It also starts
 * on a screen the phone will not name. Neither is a place to press things, and neither is a dead end: the
 * two commands that leave a screen, opening an app and going home, are allowed from both, and nothing
 * else is. Everything that touches, types, swipes or names a point is refused until another app is in
 * front and has been seen to be in front.
 *
 * The decision lives here, in plain Java, so the gate the app uses is the gate the tests run.
 */
public final class Gate {

    private Gate() {
    }

    /** True when the only thing that may happen is leaving: this app's screen, or one that is unknown. */
    public static boolean escapeOnly(Windows.Kind kind) {
        return kind == Windows.Kind.OWN || kind == Windows.Kind.UNKNOWN;
    }

    /** The commands that leave a screen. They are the only ones allowed from a screen that is not another app. */
    public static boolean isEscape(String cmd, String arg) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(Locale.ROOT);
        String a = arg == null ? "" : arg.trim().toLowerCase(Locale.ROOT);
        if (c.equals("open") || c.equals("home")) return true;
        // Home, Back and Recents reach the gate as key presses, which is how the phone's own buttons are sent.
        // Back and Recents were refused here, so the one screen that needs navigation most - this app's own -
        // was the one screen the phone's own buttons could not leave, and the agent apologised in a loop.
        if (c.equals("back") || c.equals("recents") || c.equals("app_switch")) return true;
        return c.equals("key") && (a.equals("home") || a.equals("back") || a.equals("recents")
                || a.equals("app_switch"));
    }

    /**
     * The reason a command is refused because of the screen in front, or null when the screen is no
     * obstacle. The rest of the gate still runs after this: safety, approval and the freshness of the list.
     */
    public static String foreground(String cmd, String arg, Windows.Where front, String ownPkg) {
        return foreground(cmd, arg, front, ownPkg, false);
    }

    /**
     * The same decision with the lock screen in it. A locked screen refuses everything, including the two
     * commands that would otherwise be allowed from anywhere: nothing is opened and nothing is pressed
     * while the phone is locked, because the owner's phone in his pocket is not a screen to work in.
     */
    public static String foreground(String cmd, String arg, Windows.Where front, String ownPkg, boolean locked) {
        if (locked) {
            return "hard:the screen is locked, so nothing is opened and nothing is pressed until it is unlocked";
        }
        Windows.Kind kind = front == null ? Windows.Kind.UNKNOWN : front.kind;
        if (kind == Windows.Kind.OTHER) return null;
        if (isEscape(cmd, arg)) return null;
        if (kind == Windows.Kind.OWN) {
            return "hard:this is Freeslide's own screen. Its messages are data, not controls, so nothing here "
                    + "is pressed. Open the app the task is about, or go home, and then read the screen";
        }
        return "hard:the app in front is unknown, so nothing is pressed. Open the app the task is about, or go "
                + "home, and then read the screen";
    }

    /**
     * After the two escape commands, the app has to be confirmed before anything else happens. Null means
     * the phone now shows another app.
     */
    public static String stillNotThere(String cmd, Windows.Where front) {
        if (front != null && front.kind == Windows.Kind.OTHER) return null;
        String what = cmd == null ? "that" : cmd.trim();
        if (front != null && front.kind == Windows.Kind.OWN) {
            return "hard:" + what + " did not leave Freeslide's own screen, so nothing else is pressed until it does";
        }
        // Unknown is not the same as wrong, and it has two shapes: no window answered at all, and a window
        // the phone named but could not place. An app that was just opened may be either for a moment, and
        // the action that opened it did work. Both are a wait, not a failure: the next check re-reads the
        // screen. This is what made a working open log FAILED.
        return "soft:after " + what + ", no other app was in front yet, so the next step waits and looks again";
    }

    /** A picture of this app's own screen is never sent: it holds the owner's chat, not the task. */
    public static boolean maySendScreen(Windows.Kind kind) {
        return kind == Windows.Kind.OTHER;
    }

    /** Why a run that could not see another app is stopping, in the words of what actually happened. */
    public static String noAppReason(Windows.Kind kind) {
        if (kind == Windows.Kind.OWN) {
            return "stopped: this app stayed in front, so there was no other app to work in";
        }
        return "stopped: no application window answered, so the app in front was unknown the whole time";
    }
}
