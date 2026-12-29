package com.freeslide;

/**
 * Whether a model is free to run, and what a paid one is expected to cost.
 *
 * Free is a fact about an exact model id on one endpoint, not a word in a name. Google's Gemini
 * Developer API pricing page lists the ids below as "Free of charge" for input and output on the Free
 * Tier, read on 29 December 2026:
 *
 *   gemini-3.8-flash, gemini-3.6-flash, gemini-3.5-flash-lite, gemini-3.1-flash-lite,
 *   gemini-2.5-flash-lite, gemini-helium, gemini-4-hydrogen
 *
 * The same page says Gemini Carbon and Gemini Neon are not available on the Free tier, and gives the
 * paid prices for all of the above. Two consequences the app cannot escape:
 *
 * - Free status holds on the Developer API endpoint. A request through any other endpoint (an
 *   OpenRouter route, a proxy, Vertex AI) is not covered by that price list and is treated as paid.
 * - A Google Cloud project with billing enabled is a Paid Service under Google's terms, whatever the
 *   price list says about the Free tier. The app cannot see the project's billing state, so the owner
 *   has to know it: it is written down in KNOWN_LIMITATIONS.md.
 */
public final class Prices {

    /** Exactly what the pricing page lists as free on the Free Tier of the Developer API. */
    private static final String[] FREE_IDS = {
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-2.5-flash-lite",
            "gemini-helium",
            "gemini-4-hydrogen"
    };

    /** The one endpoint where those ids are free. */
    public static final String DEVELOPER_API = "generativelanguage.googleapis.com";

    /** Cents per thousand tokens for a paid model, by family. The default is the highest of these. */
    private static final String[][] TABLE = {
            {"flash-lite", "2"},
            {"flash", "8"},
            {"pro", "20"},
            {"carbon", "20"},
            {"neon", "20"},
            {"gpt", "30"},
            {"o1", "60"},
            {"o3", "60"},
            {"claude", "30"},
    };

    private static final int DEFAULT_CENTS_PER_K = 30;

    /**
     * True only for an exact free id on the Developer API endpoint.
     *
     * The id is compared exactly after removing the "models/" prefix the Gemini API returns. Nothing
     * else is stripped, so "google/gemini-3.8-flash" is not the free id, and a paid variant such as
     * "gemini-3.8-flash-thinking" never passes because it contains a free one.
     */
    public static boolean isFree(String model, String endpoint) {
        String id = exactId(model);
        if (id == null || id.isEmpty()) return false;
        if (endpoint == null || !endpoint.toLowerCase(java.util.Locale.US).contains(DEVELOPER_API)) return false;
        for (String f : FREE_IDS) if (f.equals(id)) return true;
        return false;
    }

    /** The bare model id: "models/gemini-3.8-flash" becomes "gemini-3.8-flash". Nothing else changes. */
    static String exactId(String model) {
        if (model == null) return "";
        String m = model.trim();
        if (m.startsWith("models/")) m = m.substring("models/".length());
        return m;
    }

    /** What this many tokens of this model is expected to cost, in cents, rounded up. */
    public static int centsFor(String model, int tokens, String endpoint) {
        if (isFree(model, endpoint) || tokens <= 0) return 0;
        String m = model == null ? "" : model.toLowerCase(java.util.Locale.US);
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
