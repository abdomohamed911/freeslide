package com.freeslide;

/**
 * One search result as the model sees it.
 *
 * The date a feed gives is the date the article was published, and it is labelled that way here. The
 * model used to report it as the date of the event: it answered 29 December for a match played on
 * 25 November, because the article was published that day. The label is the fix, and it is in one place
 * so a test can hold it.
 *
 * Plain Java, no Android.
 */
public final class ResultLines {

    private ResultLines() {
    }

    /** "1. Title - url  (article published 29 Dec 2026)", or the same without the date when there is none. */
    public static String line(int number, String title, String url, String publisher, long published) {
        StringBuilder sb = new StringBuilder();
        sb.append(number).append(". ");
        String t = title == null ? "" : title.trim();
        String u = url == null ? "" : url.trim();
        String p = publisher == null ? "" : publisher.trim();
        sb.append(t.isEmpty() ? "(no title)" : t);
        if (!u.isEmpty()) sb.append(" - ").append(u);
        else if (!p.isEmpty()) sb.append(" - ").append(p);
        String when = NewsDate.spoken(published);
        if (!when.isEmpty()) sb.append("  (article published ").append(when).append(')');
        return sb.toString();
    }
}
