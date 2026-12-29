package com.freeslide;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The real load: the bytes on the phone in, a balance or a refusal out.
 *
 * The ledger is the truth on every load. It used to be read only when the snapshot was unusable, which
 * meant a snapshot could hide a transaction the ledger already had - the case where the app dies after
 * the ledger record is written and before the snapshot is saved. Now every record is validated and the
 * whole ledger is replayed on every load, the replayed balance is the one that is used, and the snapshot
 * is a cross-check that is rewritten when it disagrees.
 *
 * The rules, in the order they are applied:
 * 1. A file in the old money format is converted first, and the caller writes the converted file back
 *    through a backup. An old cent value is never read as micro-dollars.
 * 2. Every ledger record is validated. A malformed record that is not the last one refuses everything;
 *    it is never skipped, because skipping it would rebuild a balance that looks clean and is not.
 * 3. A torn final record is repaired, not dropped: the bytes are kept by the caller in a backup, and the
 *    transaction it describes is written again as a complete record, conservatively.
 * 4. The ledger is replayed, and its answer wins over the snapshot.
 * 5. Only when the ledger has no records at all does the snapshot stand on its own. Two missing files
 *    are a genuine first install; anything else that cannot be read is a refusal.
 *
 * Plain Java, so all of it is tested directly rather than through Android.
 */
public final class CreditFiles {

    public enum Kind {
        /** No files at all: a genuine first install. */
        FRESH,
        /** No ledger, but a complete snapshot in the current format. */
        SNAPSHOT,
        /** The ledger was read and replayed. This is the normal case. */
        LEDGER,
        /** Something is there and nothing could be read: no request may run. */
        REFUSED
    }

    /** What the store must do with the answer. */
    public static final class Loaded {
        public final Kind kind;
        public final Credits.State state;
        /** Non-null when the snapshot must be rewritten. */
        public final String snapshotOut;
        /** Non-null when the ledger must be rewritten, which happens after a conversion or a repair. */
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

    /** The records of one ledger, and what is wrong with it. */
    static final class Ledger {
        final List<String> good = new ArrayList<>();
        /** A final record that is not complete. */
        String torn = null;
        /** A reason, when a record before the end is malformed. */
        String bad = null;
    }

    /** Every kind of record this app writes. */
    static final Set<String> KINDS = new HashSet<>(Arrays.asList(
            "reserve", "settle", "resolve", "refund", "recovered", "pending", "hold", "hold_released",
            "reserve_refused", "settle_refused", "resolve_refused",
            "day_closed", "day_opened", "day_refused", "month_closed", "clock_backwards",
            "allowance_changed", "paid_switched", "cap_changed"));

    /** The kinds that must name the request they are about. */
    static final Set<String> NEED_ID = new HashSet<>(Arrays.asList(
            "reserve", "settle", "resolve", "refund", "recovered", "pending",
            "reserve_refused", "settle_refused", "resolve_refused"));

    private CreditFiles() {
    }

    // ------------------------------------------------------------------ writing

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
        sb.append(",\"holdDay\":").append(s.holdDay);
        sb.append(",\"holdMonth\":").append(s.holdMonth);
        appendArray(sb, "held", s.held);
        appendArray(sb, "pending", s.pending);
        appendArray(sb, "done", s.done);
        sb.append("}\n").append(Snapshot.SENTINEL).append('\n');
        return sb.toString();
    }

    private static void appendArray(StringBuilder sb, String name, List<String> values) {
        sb.append(",\"").append(name).append("\":[");
        if (values != null) {
            for (int i = 0; i < values.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(Outbound.quote(values.get(i)));
            }
        }
        sb.append(']');
    }

    // ------------------------------------------------------------------ reading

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
        return load(snapshotText, snapshotThere, ledgerText, ledgerThere, System.currentTimeMillis());
    }

    public static Loaded load(String snapshotText, boolean snapshotThere,
                              String ledgerText, boolean ledgerThere, long nowMs) {
        String snap = snapshotText == null ? "" : snapshotText;
        String led = ledgerText == null ? "" : ledgerText;
        // A file that exists but holds nothing is not a balance and not evidence of one: it is what a
        // crash or an interrupted write leaves behind. Treating it as present is what made a fresh
        // install refuse to run, because the first-install rule never got its chance.
        boolean emptySnapshot = snap.trim().isEmpty();
        boolean emptyLedger = led.trim().isEmpty();
        boolean wasEmpty = (emptySnapshot && snapshotThere) || (emptyLedger && ledgerThere);
        if (emptySnapshot) snapshotThere = false;
        if (emptyLedger) ledgerThere = false;
        String snapOut = null;
        String ledOut = null;
        String notes = "";

        // 1. The old money format is converted before anything reads it.
        if (Migrate.snapshotIsOld(snap)) {
            String converted = Migrate.snapshot(snap);
            if (converted == null) {
                return refuse("the saved balance is in the old money format and could not be converted");
            }
            snap = converted;
            snapOut = converted;
            notes = "the saved balance was converted from cents to micro-dollars";
        }
        if (Migrate.ledgerIsOld(led)) {
            String converted = Migrate.ledger(led);
            if (converted == null) {
                return refuse("the ledger is in the old money format and could not be converted");
            }
            led = converted;
            ledOut = converted;
            notes = notes.isEmpty() ? "the ledger was converted from cents to micro-dollars"
                    : notes + ", and so was the ledger";
        }

        // 2 and 3. Every record is validated, and a torn last record is repaired rather than dropped.
        Ledger records = records(led);
        if (records.bad != null) {
            return refuse(records.bad);
        }
        Credits.State fromLedger = null;
        if (!records.good.isEmpty() || records.torn != null) {
            fromLedger = Credits.replay(records.good);
            if (records.torn != null) {
                String[] note = new String[1];
                String kept = materialise(records.torn, seen(records.good), fromLedger, nowMs, note);
                List<String> all = new ArrayList<>(records.good);
                if (kept != null) all.add(kept);
                led = join(all);
                ledOut = led;
                fromLedger = Credits.replay(all);
                notes = join(notes, note[0] == null ? "the last ledger record was incomplete and was repaired" : note[0]);
            }
        }

        // 4. The ledger is the truth.
        if (fromLedger != null) {
            Credits.State saved = Snapshot.parse(snap);
            if (saved != null && !same(saved, fromLedger)) {
                notes = join(notes, "the saved balance was behind the ledger, so the ledger was used and the balance rewritten");
            }
            if (saved == null || !same(saved, fromLedger)) {
                snapOut = snapshot(fromLedger);
            }
            return new Loaded(Kind.LEDGER, fromLedger, snapOut, ledOut,
                    notes.isEmpty() ? "the balance came from the ledger" : notes);
        }

        // 5. No records at all: the snapshot may stand on its own.
        Credits.State parsed = Snapshot.parse(snap);
        if (parsed != null) {
            return new Loaded(Kind.SNAPSHOT, parsed, snapOut, ledOut,
                    notes.isEmpty() ? "the saved balance was used, because there is no ledger" : notes);
        }
        if (CreditGate.canRun(true, ledgerThere, snapshotThere, false, false)) {
            return new Loaded(Kind.FRESH, new Credits.State(), snapOut, ledOut,
                    wasEmpty
                            ? "the credit files were there but held nothing, so this is treated as a first "
                              + "install and the balance starts at zero rather than being guessed"
                            : "a genuine first install, starting an empty balance");
        }
        return refuse("the ledger and the saved balance could not be read");
    }

    private static Loaded refuse(String why) {
        return new Loaded(Kind.REFUSED, null, null, null, why);
    }

    private static String join(String a, String b) {
        if (a == null || a.isEmpty()) return b == null ? "" : b;
        if (b == null || b.isEmpty()) return a;
        return a + ", and " + b;
    }

    static String join(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        return sb.toString();
    }

    /** True when two balances say the same thing about everything the ledger can prove. */
    static boolean same(Credits.State a, Credits.State b) {
        if (a == null || b == null) return a == b;
        return a.spentToday == b.spentToday
                && a.reservedToday == b.reservedToday
                && a.paidMicroUsd == b.paidMicroUsd
                && a.paidReservedMicroUsd == b.paidReservedMicroUsd
                && eq(a.dayKey, b.dayKey)
                && eq(a.monthKey, b.monthKey)
                && a.lastSeenMs == b.lastSeenMs
                && a.held.equals(b.held)
                && a.pending.equals(b.pending)
                && a.holdDay == b.holdDay
                && a.holdMonth == b.holdMonth;
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    // ------------------------------------------------------------------ validation

    /**
     * Split the ledger into records, and say what is wrong with it.
     *
     * A record that is not the last one and does not validate is corruption, and the whole ledger is
     * refused. A record that is the last one and does not validate is a torn write, and it is repaired.
     */
    static Ledger records(String text) {
        Ledger out = new Ledger();
        String t = text == null ? "" : text;
        String[] raw = t.split("\n", -1);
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
            String why = invalid(line);
            if (why == null) {
                out.good.add(line.trim());
            } else if (last) {
                out.torn = line.trim();
            } else {
                out.bad = "ledger line " + (i + 1) + " is not a valid record (" + why
                        + "), so no request will run";
                return out;
            }
        }
        return out;
    }

    /**
     * What is wrong with one record, or null when it is a valid record.
     *
     * This is deliberately strict. A merged pair of records, a field written twice, an amount that is
     * not a plain non-negative whole number, a missing request id on a transaction, and a kind this app
     * does not write are all refused, because a balance rebuilt from a record nobody understands is a
     * balance that looks clean and is not.
     */
    public static String invalid(String line) {
        if (line == null) return "it is empty";
        String t = line.trim();
        if (!t.startsWith("{")) return "it does not start with a brace";
        String[] err = new String[1];
        Map<String, String> m = members(t, err);
        if (m == null) return err[0] == null ? "it is not a record" : err[0];
        String kind = text(m.get("kind"));
        if (kind == null || !KINDS.contains(kind)) return "the kind is missing or not one this app writes";
        if (!numberValid(m.get("at"), false)) return "the time is missing or not a whole number";
        if (text(m.get("day")) == null) return "the day is missing";
        boolean signed = kind.equals("resolve");
        if (!numberValid(m.get("credits"), signed)) return "the credits are missing or not a whole number";
        if (!numberValid(m.get("microUsd"), signed)) return "the money is missing or not a whole number";
        if (NEED_ID.contains(kind)) {
            String id = text(m.get("id"));
            if (id == null || id.isEmpty()) return "the request id is missing";
        }
        return null;
    }

    /** A quoted string field, or null when the field is absent or was not quoted. */
    static String text(String raw) {
        if (raw == null) return null;
        return raw.startsWith("\u0001") ? raw.substring(1) : null;
    }

    /** A plain non-negative whole number field, or -1. A quoted number is not a number here. */
    static long wholeLong(String raw) {
        return wholeLong(raw, false);
    }

    /** True when this member is a plain whole number, signed only where the format allows it. */
    static boolean numberValid(String raw, boolean signed) {
        return wholeLong(raw, signed) != Long.MIN_VALUE;
    }

    /**
     * A plain whole number, or -1.
     *
     * A leading minus is accepted only where the format allows a correction to be negative, which is a
     * resolve record: the provider used less than the estimate and the difference is given back.
     */
    static long wholeLong(String raw, boolean signed) {
        if (raw == null || raw.isEmpty()) return Long.MIN_VALUE;
        if (raw.startsWith("\u0001")) return Long.MIN_VALUE;
        int from = 0;
        if (raw.charAt(0) == '-') {
            if (!signed || raw.length() == 1) return Long.MIN_VALUE;
            from = 1;
        }
        for (int i = from; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < '0' || c > '9') return Long.MIN_VALUE;
        }
        try {
            return Long.parseLong(raw);
        } catch (Throwable e) {
            return Long.MIN_VALUE;
        }
    }

    static int whole(String raw, boolean signed) {
        long v = wholeLong(raw, signed);
        if (v > Integer.MAX_VALUE || v < Integer.MIN_VALUE) return -1;
        return (int) v;
    }

    static int whole(String raw) {
        return whole(raw, false);
    }

    /**
     * The members of one JSON object, in order, with quoted strings marked by a leading \u0001 so a
     * number and a string that looks like one can be told apart.
     */
    static Map<String, String> members(String t, String[] err) {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        int n = t.length();
        int i = 1;
        boolean expectName = true;
        while (i < n) {
            char c = t.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            if (c == '}') {
                i++;
                for (int j = i; j < n; j++) {
                    char d = t.charAt(j);
                    if (d != ' ' && d != '\t' && d != '\r') {
                        err[0] = "it is two records run together on one line";
                        return null;
                    }
                }
                return m;
            }
            if (expectName) {
                if (c != '"') {
                    err[0] = "a field name is not quoted";
                    return null;
                }
                StringBuilder name = new StringBuilder();
                i++;
                boolean closed = false;
                while (i < n) {
                    char d = t.charAt(i);
                    if (d == '\\' && i + 1 < n) {
                        name.append(t.charAt(i + 1));
                        i += 2;
                        continue;
                    }
                    if (d == '"') {
                        i++;
                        closed = true;
                        break;
                    }
                    name.append(d);
                    i++;
                }
                if (!closed) {
                    err[0] = "a field name is not closed";
                    return null;
                }
                while (i < n && (t.charAt(i) == ' ' || t.charAt(i) == '\t')) i++;
                if (i >= n || t.charAt(i) != ':') {
                    err[0] = "a field name has no value";
                    return null;
                }
                i++;
                while (i < n && (t.charAt(i) == ' ' || t.charAt(i) == '\t')) i++;
                String value;
                if (i < n && t.charAt(i) == '"') {
                    StringBuilder v = new StringBuilder();
                    i++;
                    boolean shut = false;
                    while (i < n) {
                        char d = t.charAt(i);
                        if (d == '\\' && i + 1 < n) {
                            v.append(t.charAt(i + 1));
                            i += 2;
                            continue;
                        }
                        if (d == '"') {
                            i++;
                            shut = true;
                            break;
                        }
                        v.append(d);
                        i++;
                    }
                    if (!shut) {
                        err[0] = "a text value is not closed";
                        return null;
                    }
                    value = "\u0001" + v;
                } else if (i < n && (t.charAt(i) == '{' || t.charAt(i) == '[')) {
                    int depth = 0;
                    int from = i;
                    while (i < n) {
                        char d = t.charAt(i);
                        if (d == '"') {
                            i++;
                            while (i < n) {
                                char e = t.charAt(i);
                                if (e == '\\') {
                                    i += 2;
                                    continue;
                                }
                                if (e == '"') {
                                    i++;
                                    break;
                                }
                                i++;
                            }
                            continue;
                        }
                        if (d == '{' || d == '[') depth++;
                        else if (d == '}' || d == ']') {
                            depth--;
                            i++;
                            if (depth == 0) break;
                            continue;
                        }
                        i++;
                    }
                    if (depth != 0) {
                        err[0] = "a nested value is not closed";
                        return null;
                    }
                    value = t.substring(from, i);
                } else {
                    int from = i;
                    while (i < n && t.charAt(i) != ',' && t.charAt(i) != '}') i++;
                    value = t.substring(from, i).trim();
                }
                if (m.containsKey(name.toString())) {
                    err[0] = "the field " + name + " appears twice in one record";
                    return null;
                }
                m.put(name.toString(), value);
                expectName = false;
                continue;
            }
            if (c == ',') {
                expectName = true;
                i++;
                continue;
            }
            err[0] = "a value is not followed by a comma or the closing brace";
            return null;
        }
        err[0] = "the record does not end";
        return null;
    }

    // ------------------------------------------------------------------ the torn last record

    /**
     * Write the transaction a torn final record describes as a complete record, conservatively.
     *
     * Nothing is invented as a charge and nothing is invented as a refund: a reservation stays a
     * reservation, which recovery settles at its estimate and marks unconfirmed. When the amount itself
     * was cut off, the documented conservative estimate is used - the whole remaining daily allowance
     * and the whole remaining monthly budget - which blocks every unsafe request until the day turns
     * over rather than letting a request that may have cost something cost nothing.
     *
     * @return the record to write, or null when the fragment carries no charge (a refund, or a repeat)
     */
    static String materialise(String torn, Set<String> already, Credits.State s, long nowMs, String[] note) {
        String kind = Credits.field(torn, "kind");
        String id = Credits.field(torn, "id");
        String day = Credits.field(torn, "day");
        long at = numberCompleteLong(torn, "at");
        if (at <= 0) at = nowMs;
        if (day == null || day.isEmpty()) day = Credits.dayKeyFor(at);
        if (kind == null) {
            String why = "the last ledger record was cut off before its kind, so the day and the month are held";
            if (note != null && note.length > 0) note[0] = why;
            return holdRecord("both", day, at, why);
        }
        if (id != null && !id.isEmpty() && already != null && already.contains(id)) {
            if (note != null && note.length > 0) {
                note[0] = "the last ledger record was cut off; it repeats request " + id + ", so it was not counted again";
            }
            return null;
        }
        if (kind.equals("refund")) {
            if (note != null && note.length > 0) {
                note[0] = "the last ledger record was a refund that was cut off; it charges nothing";
            }
            return null;
        }
        if (kind.equals("hold")) {
            // A hold that was cut off is still a hold: dropping it would release work that nobody has
            // accounted for yet.
            String scope = textComplete(torn, "scope") ? Credits.field(torn, "scope") : "both";
            if (scope == null || scope.isEmpty()) scope = "both";
            String why = "a hold that was cut off is kept, so the work it covers stays blocked";
            if (note != null && note.length > 0) note[0] = why;
            return holdRecord(scope, day, at, why);
        }
        if (!kind.equals("reserve") && !kind.equals("settle") && !kind.equals("resolve")) {
            if (note != null && note.length > 0) note[0] = "the last ledger record was cut off; it records no charge";
            return null;
        }
        boolean idKnown = id != null && !id.isEmpty() && textComplete(torn, "id");
        boolean creditsKnown = numberComplete(torn, "credits");
        boolean microKnown = numberComplete(torn, "microUsd");
        if (idKnown && creditsKnown && microKnown) {
            int credits = Credits.number(torn, "credits");
            long micro = Credits.numberLong(torn, "microUsd");
            String model = Credits.field(torn, "model");
            if (kind.equals("reserve")) {
                // A reservation is kept as a reservation, at its own estimate. Recovery settles it the
                // same way it settles any other unfinished request.
                if (note != null && note.length > 0) {
                    note[0] = "a reservation that was cut off is kept and will be settled at its estimate";
                }
                return record("reserve", id, model, credits, micro, at, day);
            }
            if (note != null && note.length > 0) note[0] = "a charge that was cut off is kept, marked unconfirmed";
            // A correction keeps its sign: a resolve that gave credits back is not a charge of zero.
            return record(kind.equals("resolve") ? "resolve" : "settle", id, model, credits, micro, at, day);
        }
        // Something is missing. A partial record is never a charge, and a partial id is never matched
        // to a real request: the day, the month or both are held, and nothing is charged.
        boolean holdDay = !creditsKnown || !idKnown;
        boolean holdMonth = !microKnown || !idKnown;
        String scope = holdDay && holdMonth ? "both" : (holdDay ? "day" : "month");
        String why = "the last ledger record was cut off with "
                + (!idKnown ? "no complete request id" : "an incomplete amount")
                + ", so " + (scope.equals("both") ? "the day and the month are held"
                        : (scope.equals("day") ? "the day is held" : "the month is held"))
                + " and nothing was charged";
        if (note != null && note.length > 0) note[0] = why;
        return holdRecord(scope, day, at, why);
    }

    /** One complete record, written again from what the fragment still said. */
    static String record(String kind, String id, String model, int credits, long micro, long at, String day) {
        boolean signed = "resolve".equals(kind);
        return "{\"kind\":" + Outbound.quote(kind)
                + ",\"id\":" + Outbound.quote(id)
                + ",\"model\":" + Outbound.quote(model == null ? "" : model)
                + ",\"provider\":" + Outbound.quote(Credits.providerOf(model))
                + ",\"credits\":" + (signed ? credits : Math.max(0, credits))
                + ",\"microUsd\":" + (signed ? micro : Math.max(0L, micro))
                + ",\"at\":" + at + ",\"day\":" + Outbound.quote(day)
                + ",\"source\":\"unconfirmed\",\"status\":\"pending\""
                + ",\"why\":\"kept from a record that was cut off\"}";
    }

    /** An unresolved hold: it blocks work and charges nothing. */
    static String holdRecord(String scope, String day, long at, String why) {
        return "{\"kind\":\"hold\",\"scope\":" + Outbound.quote(scope)
                + ",\"at\":" + at + ",\"day\":" + Outbound.quote(day)
                + ",\"credits\":0,\"microUsd\":0,\"provider\":\"\""
                + ",\"why\":" + Outbound.quote(why) + "}";
    }

    /** True when a number in this fragment is followed by a comma or a closing brace, so it is whole. */
    public static boolean numberComplete(String frag, String name) {
        return numberCompleteLong(frag, name) != Long.MIN_VALUE;
    }

    /** The same, as a value: Long.MIN_VALUE when the number was cut off. */
    static long numberCompleteLong(String frag, String name) {
        if (frag == null) return Long.MIN_VALUE;
        String key = "\"" + name + "\":";
        int i = frag.indexOf(key);
        if (i < 0) return Long.MIN_VALUE;
        int j = i + key.length();
        int from = j;
        while (j < frag.length()) {
            char c = frag.charAt(j);
            if ((c >= '0' && c <= '9') || (c == '-' && j == from)) j++;
            else break;
        }
        if (j == from) return Long.MIN_VALUE;
        if (j >= frag.length()) return Long.MIN_VALUE;   // nothing follows it: it may have been cut
        char t = frag.charAt(j);
        if (t != ',' && t != '}') return Long.MIN_VALUE;
        try {
            return Long.parseLong(frag.substring(from, j));
        } catch (Throwable e) {
            return Long.MIN_VALUE;
        }
    }

    /** True when a text field in this fragment is closed, so the value is whole. */
    public static boolean textComplete(String frag, String name) {
        if (frag == null) return false;
        String key = "\"" + name + "\":\"";
        int i = frag.indexOf(key);
        if (i < 0) return false;
        int j = i + key.length();
        while (j < frag.length()) {
            char c = frag.charAt(j);
            if (c == '\\') {
                j += 2;
                continue;
            }
            if (c == '"') return true;
            j++;
        }
        return false;
    }

    /** Every request id the readable part of the ledger has already accounted for. */
    static Set<String> seen(List<String> lines) {
        Set<String> ids = new HashSet<>();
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
     * Replay the ledger, or null when it cannot be trusted.
     *
     * {@link #lastTorn()} says in plain words what the final record cost us, when it was cut off.
     */
    public static Credits.State replay(String ledgerText) {
        TORN.set("");
        Ledger r = records(ledgerText);
        if (r.bad != null) return null;
        if (r.good.isEmpty() && r.torn == null) return null;
        Credits.State s = Credits.replay(r.good);
        if (r.torn != null) {
            String[] note = new String[1];
            String kept = materialise(r.torn, seen(r.good), s, System.currentTimeMillis(), note);
            if (kept != null) {
                List<String> all = new ArrayList<>(r.good);
                all.add(kept);
                s = Credits.replay(all);
            }
            TORN.set(note[0] == null ? "" : note[0]);
        }
        return s;
    }

    private static final ThreadLocal<String> TORN = ThreadLocal.withInitial(() -> "");

    /** What the last replay had to keep because its final record was cut off. */
    public static String lastTorn() {
        String v = TORN.get();
        return v == null ? "" : v;
    }

    // ------------------------------------------------------------------ before an append

    /** What to do before appending one record. */
    public static final class Append {
        /** The whole ledger to write instead of appending, or null when a plain append is safe. */
        public final String text;
        /** A plain reason, for the journal. */
        public final String note;
        /** True when the ledger cannot be reconciled and no request may run. */
        public final boolean refuse;

        Append(String text, String note, boolean refuse) {
            this.text = text;
            this.note = note;
            this.refuse = refuse;
        }
    }

    /**
     * Look at the final record before appending.
     *
     * A complete ledger gets a plain append. A ledger whose last record is incomplete is repaired: the
     * transaction it describes is written as a complete record, and the new record follows it, so a new
     * transaction is never concatenated onto half of an old one. Corruption anywhere else refuses.
     */
    public static Append beforeAppend(String ledgerText, String newLine) {
        return beforeAppend(ledgerText, newLine, System.currentTimeMillis());
    }

    public static Append beforeAppend(String ledgerText, String newLine, long nowMs) {
        String text = ledgerText == null ? "" : ledgerText;
        Ledger r = records(text);
        if (r.bad != null) return new Append(null, r.bad, true);
        if (r.torn == null) {
            if (!text.isEmpty() && !text.endsWith("\n")) {
                // The last record is complete but has no line ending. Appending straight onto it would
                // run two records together, so the ledger is rewritten with one between them.
                return new Append(text + "\n" + newLine.trim() + "\n",
                        "the last record had no line ending, so the ledger was rewritten before appending", false);
            }
            return new Append(null, "", false);
        }
        Credits.State s = Credits.replay(r.good);
        String[] note = new String[1];
        String kept = materialise(r.torn, seen(r.good), s, nowMs, note);
        List<String> all = new ArrayList<>(r.good);
        if (kept != null) all.add(kept);
        all.add(newLine.trim());
        return new Append(join(all), note[0] == null ? "the last ledger record was incomplete" : note[0], false);
    }
}
