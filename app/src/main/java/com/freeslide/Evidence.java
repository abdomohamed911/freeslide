package com.freeslide;

import java.util.List;

/**
 * Which line on the screen the answer actually came from.
 *
 * The report used to quote the strongest change the screen made, which is the first rows that appeared:
 * for "open Settings and tell me the Android version" that was the IMEI row, because it changed with the
 * page. The evidence is supposed to point at the row that answered the question, so this looks for a row
 * whose own words appear in the answer, and only falls back to the change when no row does.
 *
 * Plain Java, no Android.
 */
public final class Evidence {

    private Evidence() {
    }

    /**
     * The label that answered, in the form the report prints, or the change when nothing matches.
     *
     * A label has to be at least four characters and has to appear in the answer as written, so a short
     * or generic row cannot claim the answer, and a row is preferred over the change.
     */
    public static String pick(String answer, List<String> labels, String change) {
        String fallback = change == null ? "" : change;
        if (answer == null || labels == null || labels.isEmpty()) return fallback;
        String said = answer.toLowerCase(java.util.Locale.US);
        String best = "";
        for (String line : labels) {
            String text = quoted(line);
            if (text.length() < 4) continue;
            if (!said.contains(text.toLowerCase(java.util.Locale.US))) continue;
            // The longest match is the most specific row: "Android version 16" beats "16".
            if (text.length() > best.length()) best = text;
        }
        return best.isEmpty() ? fallback : best;
    }

    /** The words inside the first pair of quotes on an element line, or empty. */
    public static String quoted(String line) {
        if (line == null) return "";
        int a = line.indexOf('"');
        if (a < 0) return "";
        int b = line.indexOf('"', a + 1);
        return b > a ? line.substring(a + 1, b).trim() : "";
    }
}
