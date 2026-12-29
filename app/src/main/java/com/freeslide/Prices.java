package com.freeslide;

import java.util.Locale;

/**
 * Whether a model costs money, and what it is expected to cost.
 *
 * The app ships with models on a free tier. Anything else is treated as paid, and a paid model never
 * runs as a zero-cent request: if paid requests are switched off it is refused before it runs, and if
 * they are on it reserves an estimate in cents against the monthly cap.
 *
 * The list is a policy, not a price feed: the numbers are deliberately conservative, because being
 * wrong high costs a few held cents and being wrong low costs real money.
 */
public final class Prices {

    /** Models this app runs on a free tier. */
    private static final String[] FREE = {
            "gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.6-flash",
            "gemini-helium", "gemini-4-hydrogen", "gemini-3-flash", "gemini-3-pro-preview"
    };

    /** Cents per thousand tokens, by a piece of the model name. The default is the highest of these. */
    private static final String[][] TABLE = {
            {"flash-lite", "2"},
            {"flash", "5"},
            {"pro", "20"},
            {"gpt", "30"},
            {"o1", "60"},
            {"o3", "60"},
            {"claude", "30"},
    };

    private static final int DEFAULT_CENTS_PER_K = 30;

    public static boolean isFree(String model) {
        if (model == null) return false;
        String m = model.toLowerCase(Locale.US);
        if (m.contains("free")) return true;
        for (String f : FREE) if (m.equals(f) || m.endsWith("/" + f) || m.contains(f)) return true;
        return false;
    }

    /** What this many tokens of this model is expected to cost, in cents, rounded up. */
    public static int centsFor(String model, int tokens) {
        if (isFree(model) || tokens <= 0) return 0;
        String m = model.toLowerCase(Locale.US);
        int perK = DEFAULT_CENTS_PER_K;
        for (String[] row : TABLE) {
            if (m.contains(row[0])) {
                perK = Integer.parseInt(row[1]);
                break;
            }
        }
        return Math.max(1, (tokens * perK + 999) / 1000);
    }

    private Prices() {
    }
}
