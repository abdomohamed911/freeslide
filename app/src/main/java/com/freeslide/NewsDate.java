package com.freeslide;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * An RSS pubDate as a number of milliseconds, so a feed can be read newest first instead of in the
 * order it happened to be written.
 *
 * A feed date that cannot be read is 0, and 0 sorts last: an undated item is never shown as if it were
 * the newest thing. That is the failure this exists to stop, because a headline with no date looks
 * exactly as current as today's.
 *
 * Plain Java, no Android.
 */
public final class NewsDate {

    /** RFC 1123 first, then the shapes feeds actually send. */
    private static final String[] PATTERNS = {
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm Z",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd HH:mm:ss"
    };

    private NewsDate() {
    }

    /** Milliseconds since the epoch, or 0 when the date cannot be read. */
    public static long parse(String raw) {
        if (raw == null) return 0;
        String s = raw.trim();
        if (s.isEmpty()) return 0;
        for (String p : PATTERNS) {
            SimpleDateFormat f = new SimpleDateFormat(p, Locale.US);
            f.setLenient(false);
            if (p.endsWith("'Z'") || p.endsWith("Z")) f.setTimeZone(TimeZone.getTimeZone("UTC"));
            try {
                Date d = f.parse(s);
                if (d != null) return d.getTime();
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    /** The day of a date, as "2026-12-30" in this phone's zone, or "" for an unreadable one. */
    public static String day(long millis) {
        if (millis <= 0) return "";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(millis));
    }

    /** The same, with the month spelled out: "30 Dec 2026", the way a chat says a date. */
    public static String spoken(long millis) {
        if (millis <= 0) return "";
        return new SimpleDateFormat("d MMM yyyy", Locale.US).format(new Date(millis));
    }

    /** Newest first, undated last, and stable so two undated items keep their feed order. */
    public static <T> void sortNewestFirst(java.util.List<T> items, java.util.function.ToLongFunction<T> when) {
        if (items == null) return;
        java.util.Collections.sort(items, (a, b) -> {
            long x = when.applyAsLong(a);
            long y = when.applyAsLong(b);
            if (x == y) return 0;
            if (x <= 0) return 1;
            if (y <= 0) return -1;
            return Long.compare(y, x);
        });
    }
}
