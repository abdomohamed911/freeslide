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
    public static boolean background(String screen) {
        if (screen == null) return false;
        String s = screen.toLowerCase(Locale.ROOT);
        boolean asks = s.contains("run in background") || s.contains("run in the background");
        if (!asks) return false;
        return s.contains("allow") || s.contains("don't allow") || s.contains("ask every time")
                || s.contains("always");
    }
}
