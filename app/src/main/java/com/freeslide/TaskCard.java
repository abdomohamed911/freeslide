package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * The task card: what was asked, what state it is in, which app it is in, and the steps it really took.
 *
 * The steps are the engine's own step lines, and each one's mark comes from that line's own words: a step
 * that was blocked says blocked, one that failed says failed, and one that changed nothing is not
 * confirmed. Nothing is marked done on the strength of a plan, and the card only shows Done when the task
 * record holds completion evidence.
 *
 * Plain Java, no Android, so the marks are tested.
 */
public final class TaskCard {

    public enum Verdict { DONE, BLOCKED, FAILED, UNCONFIRMED }

    /** One line of the card: the step as the engine wrote it, and what its words say it was. */
    public static final class Row {
        public final String text;
        public final Verdict verdict;

        Row(String text, Verdict verdict) {
            this.text = text;
            this.verdict = verdict;
        }
    }

    /** How many steps the card shows. Older ones are dropped, never invented. */
    public static final int MAX_ROWS = 6;

    private TaskCard() {
    }

    /** What a step line's own words say happened. */
    public static Verdict verdictOf(String step) {
        String s = step == null ? "" : step.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.isEmpty()) return Verdict.UNCONFIRMED;
        if (s.startsWith("blocked") || s.startsWith("denied") || s.startsWith("hard:")
                || s.contains("refused") || s.contains("blocked:")) {
            return Verdict.BLOCKED;
        }
        if (s.startsWith("failed") || s.startsWith("error") || s.contains("did not go through")
                || s.contains("could not") || s.contains("timed out") || s.contains("cancelled")) {
            return Verdict.FAILED;
        }
        if (s.contains("no change") || s.contains("not confirmed") || s.contains("unconfirmed")
                || s.contains("nothing changed")) {
            return Verdict.UNCONFIRMED;
        }
        if (s.contains("verified") || s.contains("pressed") || s.contains("typed")
                || s.contains("opened") || s.contains("tapped") || s.contains("done")) {
            return Verdict.DONE;
        }
        return Verdict.UNCONFIRMED;
    }

    /** The rows to show, newest last, at most {@link #MAX_ROWS}. */
    public static List<Row> rows(List<String> steps) {
        List<Row> out = new ArrayList<>();
        if (steps == null) return out;
        // Blanks are dropped before the window is taken, so a blank never costs a real step its place.
        List<String> real = new ArrayList<>();
        for (String s : steps) {
            if (s == null || s.trim().isEmpty()) continue;
            real.add(s.trim());
        }
        int from = Math.max(0, real.size() - MAX_ROWS);
        for (int i = from; i < real.size(); i++) {
            out.add(new Row(real.get(i), verdictOf(real.get(i))));
        }
        return out;
    }

    /** Done is shown only when the task record holds evidence. A state word is not evidence. */
    public static boolean showDone(Task task) {
        return task != null && task.state() == Task.State.DONE
                && task.evidence() != null && !task.evidence().trim().isEmpty();
    }

    /** The line under the goal: the real state, and the app it is really in when that is known. */
    public static String stateLine(String state, String app) {
        String s = state == null ? "IDLE" : state.trim().toUpperCase(java.util.Locale.ROOT);
        String a = app == null ? "" : app.trim();
        return a.isEmpty() ? s : s + " · " + a;
    }

    /**
     * The evidence as a person reads it: the sentence, without the machine's tally.
     *
     * The done card read "done: Opened the Clock app and deleted the 8:30 AM alarm. SUCCESS 4, UNCERTAIN 11,
     * FAILED 3", which is honest and reads like a machine talking to itself. The counts stay in the log.
     */
    public static String plainEvidence(String evidence) {
        String e = evidence == null ? "" : evidence.trim();
        int cut = e.indexOf("SUCCESS ");
        if (cut < 0) cut = e.indexOf("| SUCCESS");
        if (cut > 0) e = e.substring(0, cut).trim();
        while (e.endsWith("|") || e.endsWith(",")) e = e.substring(0, e.length() - 1).trim();
        return e;
    }

    /** The word shown beside a step, from its verdict. */
    public static String mark(Verdict v) {
        if (v == null) return "";
        switch (v) {
            case DONE:
                return "done";
            case BLOCKED:
                return "blocked";
            case FAILED:
                return "failed";
            default:
                return "not confirmed";
        }
    }
}
