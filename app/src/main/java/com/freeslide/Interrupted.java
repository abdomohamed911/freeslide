package com.freeslide;

/**
 * What is left when the app is closed in the middle of a run.
 *
 * A force-stop takes the process, the run and the reply with it: the owner came back to his own line
 * and nothing else, and the chip said idle. The checkpoint on disk already holds where the run got to,
 * so the app can say what happened instead of starting from a blank screen. This class decides when to
 * say it and what it says; it is plain Java so both are tested without a phone.
 */
public final class Interrupted {

    private Interrupted() {
    }

    /** True when a run that never finished is on disk, nothing is running now, and the note is not stale. */
    public static boolean worth(Checkpoint.Saved saved, boolean running, long nowMs) {
        if (saved == null || running) return false;
        if (saved.goal.trim().isEmpty()) return false;
        return !saved.stale(nowMs);
    }

    /** The line the chat gets in place of the reply that never came. */
    public static String line(Checkpoint.Saved saved) {
        StringBuilder sb = new StringBuilder("Interrupted: the app was closed while this was running");
        if (saved.step > 0) sb.append(", at step ").append(saved.step);
        if (!saved.lastConfirmed.trim().isEmpty()) {
            sb.append(". The last thing it did was ").append(plain(saved.lastConfirmed));
        }
        if (saved.hasPending()) {
            sb.append(". One action was in flight when it stopped, so whether it happened is unknown: ")
                    .append(plain(saved.pending));
        }
        sb.append(". Resume carries on from there; Stop leaves it where it is.");
        return sb.toString().replace("..", ".").replace(" .", ".");
    }

    /** The line under the goal on the card: where it stopped, and what has to be true before resuming. */
    public static String cardLine(Checkpoint.Saved saved, boolean screenOn) {
        StringBuilder sb;
        if (saved.step <= 0) {
            // A note with no steps is a run that never got going: it was killed, or it failed before its first
            // action. Saying "while the app was closed" there would be a guess.
            sb = new StringBuilder("The last run stopped before its first step.");
        } else {
            sb = new StringBuilder("Stopped while the app was closed at step ").append(saved.step).append('.');
        }
        if (saved.hasPending()) {
            sb.append(" One action was in flight, so it may or may not have happened: the run looks at the")
                    .append(" screen before it does anything.");
        }
        if (!screenOn) {
            sb.append(" Screen control is off after the app was closed: turn it back on before you resume.");
        }
        return sb.toString();
    }

    /**
     * An action line as a person reads it.
     *
     * The note stores the app's own record, which carries a step id, a task id and the goal cut off with an
     * ellipsis: "s26-59 task=46a1c0c2-...|Open the Clock app and set an alarm for 6:10 AM tomorrow, then the…".
     * None of that belongs in a bubble a person reads, so the id is dropped and the sentence is left whole
     * up to the point the note cut it.
     */
    public static String plain(String action) {
        String a = action == null ? "" : action.trim();
        int bar = a.indexOf('|');
        if (bar >= 0) a = a.substring(bar + 1).trim();
        // Anything still shaped like "s12-3 task=..." at the front goes too.
        if (a.matches("^s\\d+-\\d+\\b.*")) a = a.replaceFirst("^s\\d+-\\d+\\s*", "");
        a = a.replaceFirst("task=[0-9a-fA-F-]{8,}\\s*", "");
        // The action's own record carries the verdict, a bracket tag and an observation number after the
        // sentence: "… timer. COMPLETED UNCERTAIN [verification] verified by observation #7: …". A person reads
        // the sentence; the rest belongs in the log.
        for (String stop : new String[]{" COMPLETED", " SUCCESS", " UNCERTAIN", " FAILED", " BLOCKED",
                " verified by observation", " [verification]", " ["}) {
            int at = a.indexOf(stop);
            if (at > 0) a = a.substring(0, at);
        }
        a = a.replaceAll("\\s+", " ").trim();
        if (a.endsWith("\u2026") || a.endsWith("...")) a = a.substring(0, a.length() - 1).trim();
        return oneLine(AppNames.sentence(a));
    }

    private static String oneLine(String s) {
        String t = s == null ? "" : s.trim().replace('\n', ' ');
        return t.length() > 120 ? t.substring(0, 120) + "\u2026" : t;
    }
}
