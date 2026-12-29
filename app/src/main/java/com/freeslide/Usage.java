package com.freeslide;

/**
 * The token count a provider reports, read from the text of a response or one line of a stream.
 *
 * Two shapes are in use: OpenAI's `usage` object with prompt and completion counts, and Gemini's
 * `usageMetadata` with a total. Anything else, or a response that says nothing, is 0, and 0 means the
 * ledger keeps an estimate marked pending rather than pretending the request was free.
 *
 * Plain Java with no JSON library, so the parsing can be tested without a phone.
 */
public final class Usage {

    /** Total tokens in this piece of JSON, or 0 when the provider did not say. */
    public static int tokensFrom(String json) {
        if (json == null || json.isEmpty()) return 0;
        int total = number(json, "total_tokens");
        if (total > 0) return total;
        int gemini = number(json, "totalTokenCount");
        if (gemini > 0) return gemini;
        int prompt = number(json, "prompt_tokens");
        int completion = number(json, "completion_tokens");
        if (prompt + completion > 0) return prompt + completion;
        return 0;
    }

    /** True when this piece of JSON carries a usage object at all, whatever its contents. */
    public static boolean hasUsage(String json) {
        if (json == null) return false;
        return json.contains("\"usage\"") || json.contains("\"usageMetadata\"");
    }

    /** The number after "name": in the text, or 0. */
    static int number(String json, String name) {
        String key = "\"" + name + "\"";
        int i = json.indexOf(key);
        if (i < 0) return 0;
        int j = i + key.length();
        while (j < json.length() && (json.charAt(j) == ' ' || json.charAt(j) == ':')) j++;
        StringBuilder sb = new StringBuilder();
        while (j < json.length()) {
            char c = json.charAt(j);
            if (c >= '0' && c <= '9') {
                sb.append(c);
                j++;
            } else {
                break;
            }
        }
        try {
            return Integer.parseInt(sb.toString());
        } catch (Throwable t) {
            return 0;
        }
    }

    private Usage() {
    }
}
