package com.freeslide;

import java.util.Locale;

/**
 * The task report, and the check that stops a run claiming something it did not do.
 *
 * Two rules from the brief live here, as plain functions so they can be tested without a phone:
 * a report has to carry the value that was read off the screen when the owner asked for a value,
 * and "done" on its own is not a report.
 */
public final class Report {

    private static final String[] BARE = {
            "done", "finished", "complete", "completed", "ok", "okay", "success", "task complete",
            "the task is done", "task is done", "all done", "done!", "تم", "تمت", "انتهيت", "خلصت", "تم التنفيذ"
    };

    /** Words that mean the owner asked for a number or a fact, not for something to be moved around. */
    private static final String[] VALUE_WORDS = {
            "how much", "how many", "what is", "what's", "whats", "speed", "percentage", "percent", "battery",
            "price", "cost", "name", "which", "who is", "when", "how long", "how old", "level", "balance",
            "كام", "كم", "ايه", "إيه", "سرعة", "بطارية", "سعر", "اسم", "مين", "امتى", "إمتى", "قد ايه", "قد إيه"
    };

    private static final String[] STOP = {
            "the", "and", "for", "with", "that", "this", "from", "your", "you", "was", "are", "has", "have",
            "done", "note", "notes", "task", "screen", "phone", "saved", "created", "opened", "wrote"
    };

    private Report() {
    }

    /** True when the line says nothing beyond "it is done". */
    /** The words to look for on the screen: the quoted part of the goal, or what follows "search for". */
    static String queryOf(String goal) {
        if (goal == null) return "";
        String g = goal.trim();
        int q1 = g.indexOf('"');
        int q2 = g.lastIndexOf('"');
        if (q1 >= 0 && q2 > q1) return g.substring(q1 + 1, q2).trim();
        String low = g.toLowerCase(java.util.Locale.ROOT);
        for (String lead : new String[]{"search for ", "search ", "look up ", "google ", "find "}) {
            int at = low.indexOf(lead);
            if (at >= 0) return g.substring(at + lead.length()).trim();
        }
        return g;
    }

    public static boolean bare(String closing) {
        if (closing == null) return true;
        String t = closing.trim().toLowerCase(Locale.US).replaceAll("[.!،؟?]+$", "").trim();
        if (t.isEmpty()) return true;
        for (String b : BARE) {
            if (t.equals(b)) return true;
        }
        return false;
    }

    /** True when the goal is asking for a value: a number, a name, a price, a speed. */
    public static boolean asksForValue(String goal) {
        if (goal == null) return false;
        String g = goal.toLowerCase(Locale.US);
        for (String w : VALUE_WORDS) {
            if (g.contains(w)) return true;
        }
        return false;
    }

    /** True when the closing line carries something that came off the screen: a number, or a word seen there. */
    public static boolean carriesValue(String closing, String screenText) {
        if (closing == null) return false;
        String c = closing.trim();
        if (c.matches(".*\\d.*")) return true;
        String screen = screenText == null ? "" : screenText.toLowerCase(Locale.US);
        for (String raw : c.toLowerCase(Locale.US).split("[^\\p{L}\\p{N}]+")) {
            if (raw.length() < 4) continue;
            boolean stop = false;
            for (String s : STOP) {
                if (s.equals(raw)) {
                    stop = true;
                    break;
                }
            }
            if (stop) continue;
            if (screen.contains(raw)) return true;
        }
        return false;
    }

    /**
     * What to tell the model when its done line is not good enough, or "" when it is.
     * The screen text is the numbered element list as it is right now.
     */
    public static String check(String closing, String goal, String screenText) {
        return check(closing, goal, screenText, 0);
    }

    /**
     * The same check, with how long the run has taken.
     *
     * A timer the owner asked for is compared against the countdown on the screen, because a value that is present
     * is not a value that is right: 7 minutes was answered with 8 minutes 13 seconds and passed.
     */
    public static String check(String closing, String goal, String screenText, int elapsedSec) {
        String timer = Timers.problem(goal, screenText, elapsedSec);
        if (!timer.isEmpty()) return timer;
        // A search is finished when the results are on the screen. Typing the words and pressing enter is
        // an input, and a page that is still loading is not a result.
        if (Search.isSearch(goal) && !Search.confirmedInText(queryOf(goal), screenText)) {
            return Search.notConfirmed(queryOf(goal));
        }
        if (bare(closing)) {
            return "Your done line says nothing about the phone. Look at the screen above and write done again with what is "
                    + "there now, in one sentence: the value you read, or the thing that changed. If the screen does not show "
                    + "the result, do not write done: write fail and say what is missing.";
        }
        if (asksForValue(goal) && !carriesValue(closing, screenText)) {
            return "The owner asked for a value, and your line describes the work instead of giving it. Read the number or "
                    + "the text on the screen and write done again with it in the sentence, exactly as it appears. If it is "
                    + "not on screen, write fail and say plainly that you could not read it.";
        }
        return "";
    }

    /** The same list with repeats removed, so a line never reads "Alarms, Alarms". */
    static String distinct(String list) {
        if (list == null || list.indexOf(',') < 0) return list == null ? "" : list;
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (String part : list.split(",")) {
            String t = part.trim();
            if (!t.isEmpty()) seen.add(t);
        }
        StringBuilder sb = new StringBuilder();
        for (String t : seen) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(t);
        }
        return sb.toString();
    }

    /**
     * The one message a task ends with. closing is what the model said, change is the strongest thing that
     * appeared on screen, failure is why it failed when it did, end is "done", "failed" or "stopped".
     */
    public static String build(String closing, String change, String failure, String end, int actions) {
        StringBuilder sb = new StringBuilder();
        String what = closing == null ? "" : closing.trim();
        String why = failure == null ? "" : failure.trim();
        if (what.isEmpty() && !why.isEmpty()) {
            // Nothing was said, so the reason is the sentence: "The app is not installed." not "Why: ...".
            what = Character.toUpperCase(why.charAt(0)) + why.substring(1);
            why = "";
        }
        if (what.isEmpty()) what = "The task ended without a result to report";
        sb.append(what);
        String changed = change == null ? "" : change.trim();
        if (changed.startsWith("new on screen: ")) changed = changed.substring("new on screen: ".length());
        changed = distinct(changed);
        if (!changed.isEmpty() && !what.toLowerCase(Locale.US).contains(changed.toLowerCase(Locale.US))) {
            sb.append('\n').append("On screen: ").append(changed);
        }
        if (!why.isEmpty()) sb.append('\n').append("Why: ").append(why);
        sb.append("\n\n");
        if ("done".equals(end)) sb.append("Result: done");
        else if ("stopped".equals(end)) sb.append("Result: stopped");
        else sb.append("Result: failed");
        if (actions > 0) {
            sb.append(" (").append(actions).append(actions == 1 ? " action" : " actions").append(" on the phone)");
        }
        sb.append('.');
        return sb.toString();
    }
}
