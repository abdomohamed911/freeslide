package com.freeslide;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * How long to wait before asking again.
 *
 * The report's finding: the app retried on its own clock and ignored what the server said. A server
 * that answers "Retry-After: 30" is telling us when it will listen again; retrying sooner is how a
 * key gets throttled harder. Both forms of the header count: seconds, and the HTTP date.
 */
public final class Retry {

    /** Nothing waits longer than this, however long the server asks for. */
    static final long MAX_MS = 120_000L;
    static final long MIN_MS = 1_000L;

    private Retry() {
    }

    /** The wait before attempt number attempt (0 is the first retry). */
    public static long delayMs(String retryAfterHeader, int attempt, long nowMs) {
        long asked = parse(retryAfterHeader, nowMs);
        if (asked > 0) return clamp(asked);
        long backoff = 900L * (long) Math.pow(3, Math.max(0, attempt));
        return clamp(backoff);
    }

    private static long clamp(long ms) {
        if (ms < MIN_MS) return MIN_MS;
        return Math.min(ms, MAX_MS);
    }

    /** The header in either form, in milliseconds, or 0 when it says nothing usable. */
    public static long parse(String header, long nowMs) {
        if (header == null) return 0;
        String v = header.trim();
        if (v.isEmpty()) return 0;
        boolean allDigits = true;
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c < '0' || c > '9') {
                allDigits = false;
                break;
            }
        }
        if (allDigits) {
            try {
                return Long.parseLong(v) * 1000L;
            } catch (Throwable t) {
                return 0;
            }
        }
        // The date form, as in "Retry-After: Wed, 21 Oct 2026 07:28:00 GMT".
        String[] patterns = {"EEE, dd MMM yyyy HH:mm:ss zzz", "EEEE, dd-MMM-yy HH:mm:ss zzz",
                "EEE MMM d HH:mm:ss yyyy"};
        for (String p : patterns) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p, Locale.US);
                f.setTimeZone(TimeZone.getTimeZone("GMT"));
                Date d = f.parse(v);
                if (d != null) {
                    long ms = d.getTime() - nowMs;
                    return ms > 0 ? ms : 0;
                }
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }
}
