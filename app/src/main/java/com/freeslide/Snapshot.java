package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * Reading and checking the balance snapshot, as a plain function.
 *
 * The snapshot is an optimisation, so it has to be trustworthy before it is used: it must say which
 * format it is in, it must end with the sentinel that the writer puts last, and it must parse.
 * Anything else is refused here, and the caller migrates an older file, falls back to replaying the
 * ledger, or refuses to run when there is no usable ledger either.
 *
 * The format is versioned because the money unit changed: format 1 saved cents in "paid" and
 * "paidReserved", format 2 saves micro-dollars in "paidMicro" and "paidReservedMicro". A format-1
 * snapshot is refused here rather than read, so an old cent value can never be read as micro-dollars;
 * {@link Migrate} converts it first.
 *
 * Plain Java, so the cases he named are tested: empty, no closing brace, corrupt with no ledger,
 * corrupt with a valid ledger, a genuine first install, and a file that is the wrong format.
 */
public final class Snapshot {

    /** The line the writer puts at the end of a complete snapshot. */
    public static final String SENTINEL = "#end";

    /** The format this version of the app writes. */
    public static final int FORMAT = 2;

    /**
     * The balance in this snapshot text, or null when it is empty, truncated, malformed, unsigned or
     * in an older format.
     *
     * Null means "do not trust this"; it never means "start again".
     */
    public static Credits.State parse(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.isEmpty()) return null;
        if (!t.endsWith(SENTINEL)) return null;
        int close = t.lastIndexOf('}');
        if (close < 0) return null;
        int open = t.indexOf('{');
        if (open < 0 || close <= open) return null;
        String json = t.substring(open, close + 1);
        if (Credits.number(json, "v") != FORMAT) return null;
        Credits.State s = new Credits.State();
        String day = Credits.field(json, "day");
        if (day == null || day.isEmpty()) return null;
        s.dayKey = day;
        s.monthKey = Credits.field(json, "month") == null ? "" : Credits.field(json, "month");
        s.spentToday = Credits.number(json, "spent");
        s.reservedToday = Credits.number(json, "reserved");
        s.paidMicroUsd = Credits.numberLong(json, "paidMicro");
        s.paidReservedMicroUsd = Credits.numberLong(json, "paidReservedMicro");
        s.lastSeenMs = Credits.numberLong(json, "seen");
        s.allowance = Credits.number(json, "allowance");
        s.paidEnabled = json.contains("\"paidOn\":true");
        s.capCents = Credits.number(json, "cap");
        if (s.allowance < 0 || s.capCents < 0) return null;
        // The reservations that were open when the app stopped are part of the balance: without them
        // a killed request is forgotten instead of being settled at its estimate, and the money it
        // had set aside is left reserved with nothing to settle it.
        s.held = array(json, "held");
        s.pending = array(json, "pending");
        s.done = array(json, "done");
        s.holdDay = json.contains("\"holdDay\":true");
        s.holdMonth = json.contains("\"holdMonth\":true");
        // The reservations are the concrete evidence, so they win when the two disagree: a snapshot
        // whose "reserved" is smaller than what it is holding would let the allowance be spent twice.
        //
        // A reservation whose amount cannot be read is refused rather than counted as zero: a request
        // that cost nothing and a request whose cost is unknown are not the same thing, and the
        // difference is money. Refusing sends the load to the ledger, which has the whole record.
        int heldCredits = 0;
        long heldMicro = 0;
        for (String enc : s.held) {
            String[] p = enc.split("\\|", -1);
            if (p.length < 6) return null;
            int c = whole(p[3]);
            long m = wholeLong(p[4]);
            if (c < 0 || m < 0) return null;
            heldCredits += c;
            heldMicro += m;
        }
        for (String enc : s.pending) {
            String[] p = enc.split("\\|", -1);
            if (p.length < 3) return null;
            if (whole(p[1]) < 0 || wholeLong(p[2]) < 0) return null;
        }
        s.reservedToday = Math.max(s.reservedToday, heldCredits);
        s.paidReservedMicroUsd = Math.max(s.paidReservedMicroUsd, heldMicro);
        return s;
    }

    /**
     * The strings in one of our own arrays, such as "held" and "pending".
     *
     * A missing array is an empty one. A malformed array keeps the entries that did parse, because a
     * reservation that is kept is recovered and one that is dropped is money nobody accounts for.
     */
    static List<String> array(String json, String name) {
        List<String> out = new ArrayList<>();
        String key = "\"" + name + "\":[";
        int i = json.indexOf(key);
        if (i < 0) return out;
        int j = i + key.length();
        StringBuilder cur = null;
        while (j < json.length()) {
            char c = json.charAt(j);
            if (cur == null) {
                if (c == ']') break;
                if (c == '"') cur = new StringBuilder();
                j++;
                continue;
            }
            if (c == '\\' && j + 1 < json.length()) {
                cur.append(json.charAt(j + 1));
                j += 2;
                continue;
            }
            if (c == '"') {
                out.add(cur.toString());
                cur = null;
                j++;
                continue;
            }
            cur.append(c);
            j++;
        }
        return out;
    }

    /** A whole number in this field, or -1 when it is missing or not a plain non-negative integer. */
    static int whole(String v) {
        if (v == null) return -1;
        String t = v.trim();
        if (t.isEmpty() || t.length() > 9) return -1;
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) < '0' || t.charAt(i) > '9') return -1;
        try {
            return Integer.parseInt(t);
        } catch (Throwable e) {
            return -1;
        }
    }

    static long wholeLong(String v) {
        if (v == null) return -1;
        String t = v.trim();
        if (t.isEmpty() || t.length() > 18) return -1;
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) < '0' || t.charAt(i) > '9') return -1;
        try {
            return Long.parseLong(t);
        } catch (Throwable e) {
            return -1;
        }
    }

    private Snapshot() {
    }
}
