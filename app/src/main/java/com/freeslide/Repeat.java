package com.freeslide;

import java.util.Map;

/**
 * Which repeated commands are worth refusing.
 *
 * A command that acts on the phone is refused the second time on the same screen, because it cannot
 * do anything new and a loop of presses is how a run gets stuck. A command that only talks or only
 * reads is never refused: a refused "done" has to be sayable again, "wait" has to be able to wait
 * twice on a loading screen, and reading the screen again is how a model checks what changed.
 *
 * Plain Java on purpose, so this can be tested without a phone.
 */
public final class Repeat {

    private Repeat() {
    }

    /** True for the commands that act on the phone, which are the ones a repeat can be stuck on. */
    public static boolean changesThePhone(String command) {
        String c = command == null ? "" : command.trim().toLowerCase(java.util.Locale.US);
        int sp = c.indexOf(' ');
        String verb = sp < 0 ? c : c.substring(0, sp);
        if (verb.endsWith(":")) verb = verb.substring(0, verb.length() - 1);
        switch (verb) {
            case "press": case "long": case "tap": case "type": case "swipe": case "drag":
            case "scroll": case "key":
                return true;
            default:
                return false;
        }
    }

    /**
     * True when the screen moved while a batch of commands was running, so the rest of that batch was
     * written against elements that no longer exist and must not be run.
     */
    public static boolean stopBatch(String before, String after) {
        if (before == null || after == null) return false;
        return !before.equals(after);
    }

    /** The identity of one command on one screen. */
    public static String key(String signature, String command) {
        return (signature == null ? "" : signature) + "|" + (command == null ? "" : command.trim());
    }

    /**
     * True when this command has already run on this exact screen and running it again cannot do
     * anything: only ever true for commands that act on the phone.
     */
    public static boolean refuse(Map<String, String> tried, String signature, String command) {
        if (tried == null || command == null) return false;
        if (!changesThePhone(command)) return false;
        return tried.containsKey(key(signature, command));
    }
}
