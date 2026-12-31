package com.freeslide;

import java.util.List;

/**
 * Which model the connection test uses.
 *
 * The chain is written cheapest first, so the cheapest is the first entry. The test took the last one,
 * which is the most expensive, and reported that the answer ran out of time while chat worked: it was
 * testing a model the owner had not chosen for chat and could not afford.
 *
 * Plain Java, no Android.
 */
public final class Chain {

    private Chain() {
    }

    /** The model to test with: the first of the chain, or the chosen model when the chain is empty. */
    public static String first(List<String> set, String fallback) {
        if (set != null && !set.isEmpty()) {
            String m = set.get(0);
            if (m != null && !m.trim().isEmpty()) return m.trim();
        }
        return fallback == null ? "" : fallback.trim();
    }
}
