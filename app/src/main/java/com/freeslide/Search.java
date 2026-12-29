package com.freeslide;

import java.util.List;
import java.util.Locale;

/**
 * When a search is finished, as opposed to when the typing was.
 *
 * Pressing Enter is an input, not a result. A search is done when a fresh reading shows the app that
 * should be showing results is in front, and there are result lines on the screen that contain the words
 * that were asked for and are not the field the words were typed into. A page that is still loading has
 * none of that yet, so it is not done.
 */
public final class Search {

    /** How many result lines have to be visible before it counts as a results page. */
    public static final int RESULTS = 2;

    private Search() {
    }

    /** The words worth matching: the ones longer than two letters, lowercased. */
    static String[] words(String query) {
        if (query == null) return new String[0];
        String q = query.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) return new String[0];
        String[] parts = q.split("\\s+");
        java.util.List<String> keep = new java.util.ArrayList<>();
        for (String p : parts) {
            if (p.length() > 2) keep.add(p);
        }
        return keep.toArray(new String[0]);
    }

    /**
     * True when the screen shows results for this query.
     *
     * @param query       what was searched for
     * @param expectedPkg the app that should be showing the results, or empty for any app
     * @param frontPkg    the app in front now
     * @param lines       the element lines of a fresh reading
     */
    public static boolean confirmed(String query, String expectedPkg, String frontPkg, List<String> lines) {
        if (!expectedPkg.isEmpty() && !Front.there(expectedPkg, frontPkg)) return false;
        if (lines == null || lines.isEmpty()) return false;
        String[] words = words(query);
        if (words.length == 0) return false;
        int hits = 0;
        for (String line : lines) {
            if (line == null) continue;
            String l = line.toLowerCase(Locale.ROOT);
            // The field the query was typed into is not a result.
            if (l.contains(" edit") || l.contains("focused")) continue;
            boolean all = true;
            for (String w : words) {
                if (!l.contains(w)) {
                    all = false;
                    break;
                }
            }
            if (all) hits++;
        }
        return hits >= RESULTS;
    }

    /** The same rule over the prompt text a run already has, for the done check. */
    public static boolean confirmedInText(String query, String screenText) {
        if (screenText == null) return false;
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String line : screenText.split("\n")) {
            if (!line.trim().isEmpty()) lines.add(line.trim());
        }
        return confirmed(query, "", "", lines);
    }

    /** True when the goal is a search, so the done check has to look for results. */
    public static boolean isSearch(String goal) {
        if (goal == null) return false;
        String g = goal.toLowerCase(java.util.Locale.ROOT);
        return g.contains("search") || g.contains("google") || g.contains("look up") || g.contains("find out")
                || g.contains("ابحث") || g.contains("دور على");
    }

    /** What to tell him when it cannot be confirmed. */
    public static String notConfirmed(String query) {
        return "could not confirm: the screen does not show results for \"" + (query == null ? "" : query.trim())
                + "\" yet, so the search is not reported as done";
    }
}
