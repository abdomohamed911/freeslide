package com.freeslide;

import java.util.Locale;

/**
 * Why an action or a task failed, in one word, so a run can be counted instead of read.
 *
 * The list is the owner's: planning, target, safety, permission, gesture cancelled, timeout, foreground
 * unknown, network, verification, credits.
 */
public final class Failure {

    public enum Category {
        NONE, PLANNING, TARGET, SAFETY, PERMISSION, GESTURE_CANCELLED, TIMEOUT, FOREGROUND_UNKNOWN,
        NETWORK, VERIFICATION, CREDITS, OTHER
    }

    private Failure() {
    }

    /** The category of a result line, or of a reason the app wrote itself. */
    public static Category of(String result) {
        if (result == null || result.trim().isEmpty()) return Category.OTHER;
        String r = result.trim().toLowerCase(Locale.ROOT);
        if (r.contains("no app in front") || r.contains("app in front is unknown")) return Category.FOREGROUND_UNKNOWN;
        if (r.startsWith("denied") || r.startsWith("blocked") || r.contains("refused")) return Category.SAFETY;
        if (r.contains("permission")) return Category.PERMISSION;
        if (r.contains("cancel")) return Category.GESTURE_CANCELLED;
        if (r.contains("timed out") || r.contains("no answer")) return Category.TIMEOUT;
        if (r.contains("no element") || r.contains("does not match") || r.contains("ambiguous")
                || r.contains("no such")) return Category.TARGET;
        if (r.contains("could not confirm") || r.contains("no change") || r.contains("not found on screen")) {
            return Category.VERIFICATION;
        }
        if (r.contains("credit") || r.contains("ledger")) return Category.CREDITS;
        if (r.contains("http") || r.contains("network") || r.contains("socket") || r.contains("offline")) {
            return Category.NETWORK;
        }
        if (r.startsWith("error") || r.contains("could not")) return Category.PLANNING;
        return Category.OTHER;
    }

    public static String word(Category c) {
        return c == null ? "other" : c.name().toLowerCase(Locale.ROOT);
    }
}
