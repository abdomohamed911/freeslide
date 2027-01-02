package com.freeslide;

import java.util.Locale;

/**
 * The phone's own questions, which are not screens to work in.
 *
 * On some phones Android asks "Let app always run in background?" the moment a task starts. The dialog
 * looks like any other screen to the model, so a run either presses the wrong button on it or stalls with
 * nothing said. It is the owner's question, and the run should say so and wait.
 */
public final class Prompt {

    private Prompt() {
    }

    /** True when what is on the screen is Android's own background-running question. */
    /**
     * The same question, and the window has to be a system one.
     *
     * The check ran on the labels of whatever was in front, and the app's own status line says "let the app run in
     * the background". A run stopped at 15:16 with "Android is asking whether Freeslide may run in the background"
     * sixteen minutes after the tester answered that dialog Deny, with nothing of the sort on the phone: the words
     * were the app's own, in a window that is not a question at all.
     */
    public static boolean background(String screen, String pkg) {
        if (!background(screen)) return false;
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        return p.isEmpty() || p.equals("android") || p.contains("systemui") || p.contains("permissioncontroller")
                || p.contains("packageinstaller") || p.contains("permission");
    }

    public static boolean background(String screen) {
        if (screen == null) return false;
        String s = screen.toLowerCase(Locale.ROOT);
        boolean asks = s.contains("run in background") || s.contains("run in the background");
        if (!asks) return false;
        return s.contains("allow") || s.contains("don't allow") || s.contains("ask every time")
                || s.contains("always");
    }
}
