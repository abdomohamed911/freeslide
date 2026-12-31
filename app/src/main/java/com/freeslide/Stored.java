package com.freeslide;

/**
 * What may be written to the chat file, and for how long.
 *
 * Google's Gemini API Additional Terms, section "Grounding with Google Search", allow storing the text
 * of a Grounded Result in the end user's chat history for up to two years, and allow storing Search
 * Suggestions only for the minimum time needed to comply with the law. This app therefore stores the
 * answer text and nothing else: no suggestion block, no grounding link, no markup. The suggestions and
 * the links are drawn with the live answer and are never written down.
 *
 * Plain Java, no Android, so the rule can be tested.
 */
public final class Stored {

    /** Two years, the period the terms give for storing grounded text as chat history. */
    public static final long KEEP_MS = 2L * 365L * 24L * 3600L * 1000L;

    private Stored() {
    }

    /** The text as it may be stored: tags, grounding blocks and grounding links taken out. */
    public static String onlyText(String text) {
        if (text == null) return "";
        String t = text;
        // A suggestion block is HTML; nothing of it belongs in a stored message.
        t = t.replaceAll("(?is)<[^>]*>", " ");
        // The grounding redirect Google uses for its own links.
        t = t.replaceAll("(?i)https?://vertexaisearch\\.cloud\\.google\\.com\\S*", "");
        t = t.replaceAll("(?i)https?://www\\.google\\.com/search\\S*", "");
        t = t.replaceAll("(?i)\\bsearchEntryPoint\\b|\\bgroundingChunks\\b|\\bgroundingMetadata\\b", "");
        return t.replaceAll("[ \\t]+", " ").trim();
    }

    /** Whether this text is only text: no tag, no grounding block, no grounding link. */
    public static boolean clean(String text) {
        if (text == null) return true;
        String t = text.toLowerCase(java.util.Locale.US);
        if (t.contains("<") || t.contains(">")) return false;
        if (t.contains("searchentrypoint") || t.contains("groundingchunks") || t.contains("groundingmetadata")) return false;
        if (t.contains("vertexaisearch.cloud.google.com")) return false;
        return !t.contains("google.com/search");
    }

    /** Whether a stored message is older than the two years the terms allow for chat history. */
    public static boolean expired(long at, long now) {
        if (at <= 0) return false;
        return now - at > KEEP_MS;
    }
}
