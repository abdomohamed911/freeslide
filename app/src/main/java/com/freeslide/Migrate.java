package com.freeslide;

import java.util.List;

/**
 * Converting the files written before the money unit changed.
 *
 * Format 1 kept money in cents, in a snapshot field called "paid" and in a ledger field called "cents".
 * Format 2 keeps it in micro-dollars, in "paidMicro" and "microUsd". One dollar is 10,000 micro-dollars
 * and one cent is 10,000 of them too, so every old value is multiplied by 10,000 exactly once.
 *
 * The rules this class exists to keep:
 * - An old cent value is never read as micro-dollars. Format 2 has its own field names, so a format-1
 *   file cannot be mistaken for a format-2 one; it is converted first, or refused.
 * - Converting twice changes nothing. A format-2 snapshot says so, and a converted ledger line has no
 *   "cents" field left, so a second pass finds nothing to do. That is what makes an interrupted
 *   migration safe to finish on the next start.
 * - Nothing is thrown away. The historical spending, the pending reservations and the reservations
 *   that were open all survive the conversion, including the money inside them.
 *
 * Plain Java, so the conversions are tested rather than asserted.
 */
public final class Migrate {

    /** The format before micro-dollars. */
    public static final int OLD = 1;
    /** The format now. */
    public static final int NOW = Snapshot.FORMAT;

    /** One cent, in micro-dollars. */
    public static final long PER_CENT = 10_000L;

    private Migrate() {
    }

    /** True when this snapshot was written before the unit changed. */
    public static boolean snapshotIsOld(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        int open = t.indexOf('{');
        int close = t.lastIndexOf('}');
        if (open < 0 || close <= open) return false;
        String json = t.substring(open, close + 1);
        return Credits.number(json, "v") != NOW && Credits.field(json, "day") != null;
    }

    /**
     * The same snapshot in the current format, or null when the text cannot be converted.
     *
     * The old text is never modified in place: the caller keeps a copy before writing anything.
     */
    public static String snapshot(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.isEmpty() || !t.endsWith(Snapshot.SENTINEL)) return null;
        int open = t.indexOf('{');
        int close = t.lastIndexOf('}');
        if (open < 0 || close <= open) return null;
        String json = t.substring(open, close + 1);
        if (Credits.number(json, "v") == NOW) return text;
        String day = Credits.field(json, "day");
        if (day == null || day.isEmpty()) return null;
        long paid = Credits.numberLong(json, "paid") * PER_CENT;
        long paidReserved = Credits.numberLong(json, "paidReserved") * PER_CENT;

        StringBuilder sb = new StringBuilder(256);
        sb.append("{\"v\":").append(NOW);
        sb.append(",\"day\":").append(Outbound.quote(day));
        sb.append(",\"spent\":").append(Credits.number(json, "spent"));
        sb.append(",\"reserved\":").append(Credits.number(json, "reserved"));
        String month = Credits.field(json, "month");
        sb.append(",\"month\":").append(Outbound.quote(month == null ? "" : month));
        sb.append(",\"paidMicro\":").append(paid);
        sb.append(",\"paidReservedMicro\":").append(paidReserved);
        sb.append(",\"seen\":").append(Credits.numberLong(json, "seen"));
        sb.append(",\"allowance\":").append(Credits.number(json, "allowance"));
        sb.append(",\"paidOn\":").append(json.contains("\"paidOn\":true"));
        sb.append(",\"cap\":").append(Credits.number(json, "cap"));
        sb.append(",\"held\":[");
        List<String> held = Snapshot.array(json, "held");
        for (int i = 0; i < held.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(Outbound.quote(heldEntry(held.get(i))));
        }
        sb.append("],\"pending\":[");
        List<String> pend = Snapshot.array(json, "pending");
        for (int i = 0; i < pend.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(Outbound.quote(pendingEntry(pend.get(i))));
        }
        sb.append("]}\n").append(Snapshot.SENTINEL).append('\n');
        return sb.toString();
    }

    /**
     * A held entry, "id|model|operation|credits|money|at", with its money converted.
     *
     * An entry that does not have six parts is kept as it is: the reader refuses it, and a refused
     * reservation is recovered at its estimate rather than silently dropped.
     */
    static String heldEntry(String enc) {
        if (enc == null) return "";
        String[] p = enc.split("\\|", -1);
        if (p.length < 6) return enc;
        p[4] = Long.toString(parse(p[4]) * PER_CENT);
        return join(p);
    }

    /** A pending entry, "id|credits|money", with its money converted. */
    static String pendingEntry(String enc) {
        if (enc == null) return "";
        String[] p = enc.split("\\|", -1);
        if (p.length < 3) return enc;
        p[2] = Long.toString(parse(p[2]) * PER_CENT);
        return join(p);
    }

    private static String join(String[] p) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < p.length; i++) {
            if (i > 0) sb.append('|');
            sb.append(p[i]);
        }
        return sb.toString();
    }

    private static long parse(String v) {
        try {
            return Long.parseLong(v.trim());
        } catch (Throwable t) {
            return 0L;
        }
    }

    /** True when any line of this ledger still carries the old money field. */
    public static boolean ledgerIsOld(String text) {
        if (text == null || text.isEmpty()) return false;
        for (String line : text.split("\n")) {
            if (centsField(line) >= 0) return true;
        }
        return false;
    }

    /**
     * The same ledger in the current format, line for line, or null when a line cannot be converted.
     *
     * Only the money field is touched: the order of the lines, every other field and the reasons
     * written in them are left exactly as they were, so the audit trail still reads as history.
     */
    public static String ledger(String text) {
        if (text == null) return null;
        StringBuilder out = new StringBuilder(text.length() + 64);
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isEmpty()) {
                if (i < lines.length - 1) out.append('\n');
                continue;
            }
            String converted = convertLine(line);
            if (converted == null) return null;
            out.append(converted);
            if (i < lines.length - 1) out.append('\n');
        }
        return out.toString();
    }

    private static String convertLine(String text) {
        int at = centsField(text);
        if (at < 0) return text;
        int from = at + "\"cents\":".length();
        int to = from;
        while (to < text.length()) {
            char c = text.charAt(to);
            if (c == '-' || (c >= '0' && c <= '9')) to++;
            else break;
        }
        String raw = text.substring(from, to);
        if (raw.isEmpty() || "-".equals(raw)) {
            // A money field with no number in it cannot be converted, and converting it to zero would
            // lose a charge. The whole ledger is refused instead.
            return null;
        }
        long value = parse(raw) * PER_CENT;
        return text.substring(0, at) + "\"microUsd\":" + value + text.substring(to);
    }

    /**
     * Where the old money field starts, or -1.
     *
     * The scan skips quoted strings, so a word in a reason such as "cents" is not mistaken for the
     * field itself.
     */
    static int centsField(String line) {
        if (line == null) return -1;
        boolean inString = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                if (line.startsWith("\"cents\":", i)) return i;
                inString = true;
            }
        }
        return -1;
    }
}
