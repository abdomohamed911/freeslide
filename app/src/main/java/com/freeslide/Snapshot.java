package com.freeslide;

/**
 * Reading and checking the balance snapshot, as a plain function.
 *
 * The snapshot is an optimisation, so it has to be trustworthy before it is used: it must end with the
 * sentinel that the writer puts last, and it must parse. Anything else is refused here, and the caller
 * falls back to replaying the ledger, or refuses to run when there is no usable ledger either.
 *
 * Plain Java, so the five cases he named can be tested: empty, no closing brace, corrupt with no ledger,
 * corrupt with a valid ledger, and a genuine first install.
 */
public final class Snapshot {

    /** The line the writer puts at the end of a complete snapshot. */
    public static final String SENTINEL = "#end";

    /**
     * The balance in this snapshot text, or null when it is empty, truncated, malformed or unsigned.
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
        Credits.State s = new Credits.State();
        String day = Credits.field(json, "day");
        if (day == null || day.isEmpty()) return null;
        s.dayKey = day;
        s.monthKey = Credits.field(json, "month") == null ? "" : Credits.field(json, "month");
        s.spentToday = Credits.number(json, "spent");
        s.reservedToday = Credits.number(json, "reserved");
        s.paidMicroUsd = Credits.numberLong(json, "paid");
        s.paidReservedMicroUsd = Credits.numberLong(json, "paidReserved");
        s.lastSeenMs = Credits.numberLong(json, "seen");
        s.allowance = Credits.number(json, "allowance");
        s.paidEnabled = json.contains("\"paidOn\":true");
        s.capCents = Credits.number(json, "cap");
        if (s.allowance < 0 || s.capCents < 0) return null;
        s.held = new java.util.ArrayList<>();
        s.pending = new java.util.ArrayList<>();
        return s;
    }

    private Snapshot() {
    }
}
