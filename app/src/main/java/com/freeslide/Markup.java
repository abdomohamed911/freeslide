package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * The small amount of formatting a chat answer may carry: bold, a link, a bullet line.
 *
 * The app draws it itself, from a plain string, so nothing an answer says can become a web view or an
 * image: the worst it can do is make a word bold or a link tappable. The parser is plain Java so the
 * offsets can be tested without a phone.
 */
public final class Markup {

    public static final int BOLD = 1;
    public static final int LINK = 2;

    /** A stretch of the rendered text that is drawn differently, with where it starts and ends. */
    public static final class Span {
        public final int start, end, kind;
        public final String url;

        Span(int start, int end, int kind, String url) {
            this.start = start;
            this.end = end;
            this.kind = kind;
            this.url = url == null ? "" : url;
        }
    }

    /** The text to draw and the spans over it, with the markers already gone. */
    public static final class Rendered {
        public final String text;
        public final List<Span> spans;

        Rendered(String text, List<Span> spans) {
            this.text = text;
            this.spans = spans;
        }
    }

    private Markup() {
    }

    public static Rendered render(String in) {
        String s = in == null ? "" : in;
        StringBuilder out = new StringBuilder(s.length());
        List<Span> spans = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            // Bold: **two stars** around something, on one line.
            if (s.startsWith("**", i)) {
                int close = s.indexOf("**", i + 2);
                int lineEnd = s.indexOf('\n', i + 2);
                if (close > i + 2 && (lineEnd < 0 || close < lineEnd)) {
                    int start = out.length();
                    out.append(s, i + 2, close);
                    spans.add(new Span(start, out.length(), BOLD, ""));
                    i = close + 2;
                    continue;
                }
            }
            // A link: an http address, drawn as the address itself and tappable.
            if (s.startsWith("http://", i) || s.startsWith("https://", i)) {
                int end = i;
                while (end < s.length()) {
                    char c = s.charAt(end);
                    if (Character.isWhitespace(c) || c == ')' || c == ']' || c == '"' || c == '<') break;
                    end++;
                }
                if (end > i + 8) {
                    int start = out.length();
                    out.append(s, i, end);
                    spans.add(new Span(start, out.length(), LINK, s.substring(i, end)));
                    i = end;
                    continue;
                }
            }
            out.append(s.charAt(i));
            i++;
        }
        return new Rendered(out.toString(), spans);
    }

    /** Whether the text is mostly Arabic script, so a line can be laid out right to left. */
    public static boolean isRtl(String text) {
        if (text == null) return false;
        int arabic = 0, latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) arabic++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) latin++;
        }
        return arabic > latin;
    }

    /** The text with every bullet line's marker kept, for a reader that cannot draw bullets. */
    public static int bullets(String text) {
        if (text == null || text.isEmpty()) return 0;
        int n = 0;
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (t.startsWith("- ") || t.startsWith("* ")) n++;
        }
        return n;
    }
}
