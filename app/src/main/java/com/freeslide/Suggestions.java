package com.freeslide;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The suggestion cards on an empty chat.
 *
 * They are not written by hand: each one is a goal the owner has actually typed before, newest first,
 * without duplicates and without the one already in the box. If there is no history there are no cards,
 * and the screen says nothing rather than inventing a prompt for him to press.
 *
 * Plain Java, no Android.
 */
public final class Suggestions {

    public static final int MAX = 3;

    private Suggestions() {
    }

    /**
     * Up to three real goals to offer, from the goals the owner has typed before, newest first.
     *
     * @param previous goals already used, newest first
     * @param current  what is in the input now, which is not offered back
     */
    public static List<String> from(List<String> previous, String current) {
        List<String> out = new ArrayList<>();
        if (previous == null) return out;
        String skip = current == null ? "" : current.trim();
        Set<String> seen = new LinkedHashSet<>();
        for (String g : previous) {
            if (g == null) continue;
            String t = g.trim().replace('\n', ' ');
            if (t.isEmpty()) continue;
            if (!skip.isEmpty() && t.equalsIgnoreCase(skip)) continue;
            if (t.length() > 120) t = t.substring(0, 120) + "…";
            if (!seen.add(t.toLowerCase(java.util.Locale.ROOT))) continue;
            out.add(t);
            if (out.size() >= MAX) break;
        }
        return out;
    }
}
