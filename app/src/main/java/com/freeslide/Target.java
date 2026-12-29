package com.freeslide;

import java.util.List;
import java.util.Locale;

/**
 * Which element the model meant when it named one instead of giving a number.
 *
 * One match is the answer. Two matches are not: pressing the first of two controls with the same words
 * is how the wrong thing gets pressed, and a refusal costs one step while a wrong press costs the task.
 * So this returns the element, or nothing, or "more than one" and lets the caller say which.
 */
public final class Target {

    /** Nothing on the screen has that name. */
    public static final int NONE = 0;
    /** More than one element matches, so the name does not pick one. */
    public static final int AMBIGUOUS = -1;

    /** 1-based element number, or NONE, or AMBIGUOUS. */
    public static int pick(List<String> labels, String name) {
        if (labels == null || name == null) return NONE;
        String want = name.trim().toLowerCase(Locale.US);
        if (want.isEmpty()) return NONE;
        int exact = 0;
        int contains = 0;
        int containsCount = 0;
        for (int i = 0; i < labels.size(); i++) {
            String raw = labels.get(i);
            if (raw == null) continue;
            String low = raw.toLowerCase(Locale.US);
            String bare = stripNumber(low);
            if (bare.equals(want)) {
                if (exact != 0) return AMBIGUOUS;
                exact = i + 1;
            } else if (bare.contains(want)) {
                containsCount++;
                if (contains == 0) contains = i + 1;
            }
        }
        if (exact != 0) return exact;
        if (containsCount == 1) return contains;
        if (containsCount > 1) return AMBIGUOUS;
        return NONE;
    }

    /** The label without the "#3 " prefix the list puts in front of it. */
    static String stripNumber(String label) {
        String s = label.trim();
        if (s.startsWith("#")) {
            int sp = s.indexOf(' ');
            if (sp > 0) return s.substring(sp + 1).trim();
        }
        return s;
    }

    private Target() {
    }
}
