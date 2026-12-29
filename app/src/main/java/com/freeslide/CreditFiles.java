package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * The real load: the bytes on the phone in, a balance or a refusal out.
 *
 * This used to live inside CreditStore, which needs Android, so only the pieces around it could be
 * tested. It is here now, as plain Java, and CreditStore is a thin wrapper that reads two files, calls
 * this, and writes back what it says to write. That means the tests exercise the code the phone runs,
 * not a copy of it.
 *
 * The rules, in the order they are applied:
 * 1. A file in the old money format is converted first, and the caller writes the converted file back
 *    through a backup. An old cent value is never read as micro-dollars.
 * 2. A complete snapshot in the current format is used, with the reservations it was holding.
 * 3. Otherwise the ledger is replayed. A malformed line in the middle refuses everything; a torn final
 *    line is kept conservatively, because the charge it may describe must not become zero.
 * 4. Two missing files are a genuine first install. Anything else that cannot be read is a refusal.
 */
public final class CreditFiles {

    public enum Kind {
        /** No files at all: a genuine first install. */
        FRESH,
        /** A complete snapshot in the current format was used. */
        SNAPSHOT,
        /** The snapshot was unusable, so the balance was rebuilt from the ledger. */
        LEDGER,
        /** Something is there and nothing could be read: no request may run. */
        REFUSED
    }

    /** What the store must do with the answer. */
    public static final class Loaded {
        public final Kind kind;
        public final Credits.State state;
        /** Non-null when the snapshot must be rewritten, which happens after a conversion. */
        public final String snapshotOut;
        /** Non-null when the ledger must be rewritten, which happens after a conversion. */
        public final String ledgerOut;
        /** One line for the journal, in plain words. */
        public final String why;

        Loaded(Kind kind, Credits.State state, String snapshotOut, String ledgerOut, String why) {
            this.kind = kind;
            this.state = state;
            this.snapshotOut = snapshotOut;
            this.ledgerOut = ledgerOut;
            this.why = why;
        }
    }

    private CreditFiles() {
    }

    /** The snapshot text for a balance, in the current format, with the sentinel last. */
    public static String snapshot(Credits.State s) {
        StringBuilder sb = new StringBuilder(256);
        sb.append("{\"v\":").append(Snapshot.FORMAT);
        sb.append(",\"day\":").append(Outbound.quote(s.dayKey == null ? "" : s.dayKey));
        sb.append(",\"spent\":").append(s.spentToday);
        sb.append(",\"reserved\":").append(s.reservedToday);
        sb.append(",\"month\":").append(Outbound.quote(s.monthKey == null ? "" : s.monthKey));
        sb.append(",\"paidMicro\":").append(s.paidMicroUsd);
        sb.append(",\"paidReservedMicro\":").append(s.paidReservedMicroUsd);
        sb.append(",\"seen\":").append(s.lastSeenMs);
        sb.append(",\"allowance\":").append(s.allowance);
        sb.append(",\"paidOn\":").append(s.paidEnabled);
        sb.append(",\"cap\":").append(s.capCents);
        // Requests that were running when the app stopped. Without these a killed request would be
        // forgotten instead of settled at its estimate, and its money would stay reserved for ever.
        sb.append(",\"held\":[");
        if (s.held != null) {
            for (int i = 0; i < s.held.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(Outbound.quote(s.held.get(i)));
            }
        }
        sb.append("],\"pending\":[");
        if (s.pending != null) {
            for (int i = 0; i < s.pending.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(Outbound.quote(s.pending.get(i)));
            }
        }
        sb.append("]}\n").append(Snapshot.SENTINEL).append('\n');
        return sb.toString();
    }

    /**
     * Read the two files.
     *
     * @param snapshotText  the snapshot file's text, or null/empty when there is none
     * @param snapshotThere whether the snapshot file exists at all
     * @param ledgerText    the ledger file's text, or null/empty when there is none
     * @param ledgerThere   whether the ledger file exists at all
     */
    public static Loaded load(String snapshotText, boolean snapshotThere,
                              String ledgerText, boolean ledgerThere) {
        String snap = snapshotText == null ? "" : snapshotText;
        String led = ledgerText == null ? "" : ledgerText;
        String snapOut = null;
        String ledOut = null;
        String notes = "";

        // 1. The old money format is converted before anything reads it.
        if (Migrate.snapshotIsOld(snap)) {
            String converted = Migrate.snapshot(snap);
            if (converted == null) {
                return new Loaded(Kind.REFUSED, null, null, null,
                        "the saved balance is in the old money format and could not be converted");
            }
            snap = converted;
            snapOut = converted;
            notes = "the saved balance was converted from cents to micro-dollars";
        }
        if (Migrate.ledgerIsOld(led)) {
            String converted = Migrate.ledger(led);
            if (converted == null) {
                return new Loaded(Kind.REFUSED, null, null, null,
                        "the ledger is in the old money format and could not be converted");
            }
            led = converted;
            ledOut = converted;
            notes = notes.isEmpty() ? "the ledger was converted from cents to micro-dollars"
                    : notes + ", and so was the ledger";
        }

        // 2. A complete snapshot in the current format, including what it was holding.
        Credits.State parsed = Snapshot.parse(snap);
        if (parsed != null) {
            return new Loaded(Kind.SNAPSHOT, parsed, snapOut, ledOut,
                    notes.isEmpty() ? "the saved balance was used" : notes);
        }

        // 3. The ledger, which is the truth.
        Credits.State replayed = replay(led);
        if (replayed != null) {
            String torn = lastTorn();
            return new Loaded(Kind.LEDGER, replayed, snapOut, ledOut,
                    (notes.isEmpty() ? "" : notes + ", and ") + "the balance was rebuilt from the ledger"
                            + (torn.isEmpty() ? "" : " (" + torn + ")"));
        }
        String ledgerProblem = tornProblem(led);
        if (ledgerProblem != null) {
            return new Loaded(Kind.REFUSED, null, null, null, ledgerProblem);
        }

        // 4. Two missing files are a first install. Anything else is a refusal.
        if (CreditGate.canRun(true, ledgerThere, snapshotThere, false, false)) {
            Credits.State fresh = new Credits.State();
            return new Loaded(Kind.FRESH, fresh, snapOut, ledOut,
                    "a genuine first install, starting an empty balance");
        }
        return new Loaded(Kind.REFUSED, null, null, null,
                "the ledger and the saved balance could not be read");
    }

    /**
     * Replay the ledger, or null when it cannot be trusted.
     *
     * {@link #lastTorn()} says in plain words what the final line cost us, when it was cut off.
     */
    public static Credits.State replay(String ledgerText) {
        String text = ledgerText == null ? "" : ledgerText;
        TORN.set("");
        if (text.trim().isEmpty()) return null;
        String[] raw = text.split("\n", -1);
        List<String> good = new ArrayList<>();
        String lastBad = null;
        for (int i = 0; i < raw.length; i++) {
            String line = raw[i];
            if (line.trim().isEmpty()) continue;
            boolean last = true;
            for (int j = i + 1; j < raw.length; j++) {
                if (!raw[j].trim().isEmpty()) {
                    last = false;
                    break;
                }
            }
            if (!complete(line)) {
                if (last) {
                    lastBad = line;
                    break;
                }
                return null;
            }
            good.add(line);
        }
        if (good.isEmpty() && lastBad == null) return null;
        Credits.State s = Credits.replay(good);
        if (lastBad != null) TORN.set(keepTorn(s, lastBad, seen(good)));
        return s;
    }

    /** What the last replay had to keep because its final line was cut off. */
    private static final ThreadLocal<String> TORN = ThreadLocal.withInitial(() -> "");

    /** What the last replay had to keep because its final line was cut off. */
    public static String lastTorn() {
        String v = TORN.get();
        return v == null ? "" : v;
    }

    private static boolean complete(String line) {
        String t = line.trim();
        if (!t.startsWith("{") || !t.endsWith("}")) return false;
        return Credits.field(t, "kind") != null;
    }

    /**
     * Every request id the readable part of the ledger has already accounted for.
     *
     * A cut-off line that names one of them is a second copy of a transaction, not a new one, and
     * counting it again would charge the owner twice for one request.
     */
    static java.util.Set<String> seen(List<String> lines) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        if (lines == null) return ids;
        for (String line : lines) {
            String kind = Credits.field(line, "kind");
            String id = Credits.field(line, "id");
            if (id == null || id.isEmpty() || kind == null) continue;
            if (kind.equals("reserve") || kind.equals("settle") || kind.equals("resolve")
                    || kind.equals("refund") || kind.equals("recovered")) {
                ids.add(id);
            }
        }
        return ids;
    }

    /**
     * A final line that was cut off mid-write.
     *
     * It is not proof of anything, so it is never read as a finished transaction. It is also not
     * nothing: if it names a reservation, the request may have run and the provider may have charged
     * for it, so the reservation is kept and will be settled at its estimate, marked unconfirmed. A
     * settlement that was cut off keeps its charge the same way. Nothing here ever sets a charge to
     * zero.
     */
    static String keepTorn(Credits.State s, String line, java.util.Set<String> already) {
        String kind = Credits.field(line, "kind");
        String id = Credits.field(line, "id");
        int credits = Credits.number(line, "credits");
        long microUsd = Credits.numberLong(line, "microUsd");
        if (kind == null) {
            return "the last ledger line was cut off and could not be read";
        }
        if (id != null && !id.isEmpty() && already != null && already.contains(id)) {
            // This request is already in the readable part of the ledger. Counting the fragment as
            // well would charge it twice, so the fragment adds nothing.
            return "the last ledger line was cut off; it repeats request " + id + ", so it was not counted again";
        }
        if (kind.equals("reserve")) {
            // The ledger class keeps the reservation, so the balance arithmetic stays in one place.
            Credits.keepUnconfirmed(s, id, Credits.field(line, "model"), credits, microUsd,
                    Credits.numberLong(line, "at"));
            return "a reservation that was cut off is kept and will be settled at its estimate";
        }
        if (kind.equals("settle") || kind.equals("resolve")) {
            Credits.keepCharge(s, kind.equals("settle") ? id : null, credits, microUsd);
            return "a charge that was cut off is kept, marked unconfirmed";
        }
        return "the last ledger line was cut off; it records no charge";
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }

    /** A plain reason the ledger was refused, or null when it was only empty. */
    static String tornProblem(String ledgerText) {
        String text = ledgerText == null ? "" : ledgerText;
        if (text.trim().isEmpty()) return null;
        String[] raw = text.split("\n", -1);
        for (int i = 0; i < raw.length; i++) {
            String line = raw[i];
            if (line.trim().isEmpty()) continue;
            if (complete(line)) continue;
            boolean last = true;
            for (int j = i + 1; j < raw.length; j++) {
                if (!raw[j].trim().isEmpty()) {
                    last = false;
                    break;
                }
            }
            if (!last) {
                return "the ledger has a line that is not a record (" + (i + 1) + "), so no request will run";
            }
        }
        return null;
    }
}
