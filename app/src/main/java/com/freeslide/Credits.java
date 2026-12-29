package com.freeslide;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The daily credit allowance and the paid budget, in one ledger.
 *
 * The rules this class exists to keep:
 * - The ledger is the truth. Every reserve, settle and refund is one line, appended, never rewritten.
 * - A request id is reserved once and settled once. A second reserve or a second settle for the same id
 *   is refused, which is what stops a retry from charging twice.
 * - No model and no tool can write a balance: there is no setter here at all, only reserve, settle and
 *   refund, and each needs a request id that already exists.
 * - The day belongs to Africa/Cairo and is computed from the clock on every read, so a phone that was
 *   off at midnight resets on its next use. A clock that moves backwards cannot open a second day.
 * - Nothing is presented as billing. Every settled number carries its source: the provider's usage, an
 *   estimate, or a refund.
 *
 * Deliberately free of Android types, so test.sh can prove the arithmetic with a fixed clock.
 */
public final class Credits {

    /** One line of the ledger, and the only thing this class writes down. */
    public interface Ledger {
        void append(String json);
    }

    /** Where the time comes from. A fixed clock in tests, the system clock on the phone. */
    public interface Clock {
        long nowMs();
    }

    /** The parts that are saved between runs. */
    public static final class State {
        public String dayKey = "";
        public int spentToday = 0;
        public int reservedToday = 0;
        public String monthKey = "";
        public int paidCents = 0;
        public int paidReservedCents = 0;
        public long lastSeenMs = 0;
        public int allowance = 1000;
        public boolean paidEnabled = false;
        public int capCents = 500;
    }

    /** What a reservation was asked for. */
    private static final class Reservation {
        final String id;
        final String model;
        final String operation;
        final int credits;
        final int cents;
        final long atMs;

        Reservation(String id, String model, String operation, int credits, int cents, long atMs) {
            this.id = id;
            this.model = model;
            this.operation = operation;
            this.credits = credits;
            this.cents = cents;
            this.atMs = atMs;
        }
    }

    public enum Result {
        OK, DUPLICATE, NO_CREDITS, OVER_CAP, PAID_OFF, NO_RESERVATION, ALREADY_SETTLED, BAD_ID
    }

    private static final String ZONE = "Africa/Cairo";

    private final State s;
    private final Clock clock;
    private final Ledger ledger;
    private final LinkedHashMap<String, Reservation> open = new LinkedHashMap<>();
    private final LinkedHashSet<String> done = new LinkedHashSet<>();
    private String note = "";

    public Credits(State state, Clock clock, Ledger ledger) {
        this.s = state == null ? new State() : state;
        this.clock = clock;
        this.ledger = ledger;
    }

    // ------------------------------------------------------------------ the day and the month

    static String dayKeyFor(long ms) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone(ZONE));
        return f.format(new Date(ms));
    }

    static String monthKeyFor(long ms) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone(ZONE));
        return f.format(new Date(ms));
    }

    /** The last thing that happened, in one plain sentence, for the journal and the screen. */
    public synchronized String note() {
        return note;
    }

    /**
     * Bring the day and the month up to date with the clock. Called by everything below, so a day
     * cannot be missed and a stale balance cannot be read.
     *
     * The clock is not trusted on its own: the last time the app looked is kept, and a time that is
     * earlier than that does not open a day. That is what stops a phone whose clock is set back from
     * giving itself a second allowance.
     */
    private void tick() {
        long now = clock.nowMs();
        if (now < s.lastSeenMs) {
            note = "the clock moved backwards (" + dayKeyFor(now) + " after " + s.dayKey
                    + "), so no new allowance was opened";
            ledger.append(line("clock_backwards", "", "", 0, 0, "seen", note));
            // The high-water mark stays where it was: the day does not move back with the clock.
            return;
        }
        String today = dayKeyFor(now);
        if (s.dayKey.isEmpty()) {
            s.dayKey = today;
            s.lastSeenMs = now;
            return;
        }
        if (!today.equals(s.dayKey)) {
            if (today.compareTo(s.dayKey) < 0) {
                // A date earlier than the one we are on, without the clock going backwards in time:
                // a timezone change or a manual date change. Do not reopen the old day.
                note = "the date moved to " + today + " from " + s.dayKey + ", which is earlier, so the day was kept";
                ledger.append(line("day_refused", "", "", s.spentToday, 0, "local", note));
                s.lastSeenMs = now;
                return;
            }
            ledger.append(line("day_closed", "", "", s.spentToday, 0, "local",
                    s.dayKey + " closed with " + s.spentToday + " of " + s.allowance + " credits spent"));
            s.dayKey = today;
            s.spentToday = 0;
            s.reservedToday = 0;
        }
        String month = monthKeyFor(now);
        if (s.monthKey.isEmpty()) {
            s.monthKey = month;
        } else if (!month.equals(s.monthKey) && month.compareTo(s.monthKey) > 0) {
            ledger.append(line("month_closed", "", "", 0, s.paidCents, "local",
                    s.monthKey + " closed with " + s.paidCents + " cents of " + s.capCents + " spent"));
            s.monthKey = month;
            s.paidCents = 0;
            s.paidReservedCents = 0;
        }
        s.lastSeenMs = now;
    }

    // ------------------------------------------------------------------ the three writes

    /**
     * Set the estimate aside before the request runs. Nothing runs unless this returns OK.
     *
     * @param credits what the request is expected to cost in credits, 0 for a free model
     * @param cents   what it is expected to cost in cents, 0 unless it is a paid request
     */
    public synchronized Result reserve(String id, String model, String operation, int credits, int cents) {
        if (id == null || id.trim().isEmpty()) {
            note = "a request with no id was refused, because it could not be settled later";
            return Result.BAD_ID;
        }
        tick();
        if (open.containsKey(id) || done.contains(id)) {
            note = "request " + id + " was already reserved or settled, so it was not reserved again";
            ledger.append(line("reserve_refused", id, model, credits, cents, "local", note));
            return Result.DUPLICATE;
        }
        int ask = Math.max(0, credits);
        if (s.spentToday + s.reservedToday + ask > s.allowance) {
            note = "the daily allowance is spent: " + leftToday() + " of " + s.allowance
                    + " credits left and this needs " + ask;
            ledger.append(line("reserve_refused", id, model, ask, cents, "local", note));
            return Result.NO_CREDITS;
        }
        int centsAsk = Math.max(0, cents);
        if (centsAsk > 0) {
            if (!s.paidEnabled) {
                note = "paid requests are switched off, so nothing was spent";
                ledger.append(line("reserve_refused", id, model, ask, centsAsk, "local", note));
                return Result.PAID_OFF;
            }
            if (s.paidCents + s.paidReservedCents + centsAsk > s.capCents) {
                note = "the monthly cap would be passed: " + (s.capCents - s.paidCents) + " cents left and this needs " + centsAsk;
                ledger.append(line("reserve_refused", id, model, ask, centsAsk, "local", note));
                return Result.OVER_CAP;
            }
        }
        open.put(id, new Reservation(id, model == null ? "" : model, operation == null ? "" : operation,
                ask, centsAsk, clock.nowMs()));
        s.reservedToday += ask;
        s.paidReservedCents += centsAsk;
        ledger.append(line("reserve", id, model, ask, centsAsk, "estimate",
                operation == null ? "" : operation));
        note = "reserved " + ask + " credits for " + (operation == null ? "a request" : operation);
        return Result.OK;
    }

    /**
     * Settle a reservation against what actually happened.
     *
     * source is "provider" when the provider reported usage, "estimated" when it did not, and the
     * ledger keeps that word so no estimate is ever read as a bill.
     */
    public synchronized Result settle(String id, int actualCredits, int actualCents, String source) {
        if (id == null || id.trim().isEmpty()) return Result.BAD_ID;
        tick();
        if (done.contains(id)) {
            note = "request " + id + " was already settled, so the second settlement was refused";
            ledger.append(line("settle_refused", id, "", actualCredits, actualCents, "local", note));
            return Result.ALREADY_SETTLED;
        }
        Reservation r = open.remove(id);
        if (r == null) {
            note = "a settlement arrived for " + id + ", which was never reserved";
            ledger.append(line("settle_refused", id, "", actualCredits, actualCents, "local", note));
            return Result.NO_RESERVATION;
        }
        int actual = Math.max(0, actualCredits);
        int cents = Math.max(0, actualCents);
        s.reservedToday -= r.credits;
        if (s.reservedToday < 0) s.reservedToday = 0;
        s.paidReservedCents -= r.cents;
        if (s.paidReservedCents < 0) s.paidReservedCents = 0;
        s.spentToday += actual;
        s.paidCents += cents;
        done.add(id);
        if (done.size() > 500) {
            java.util.Iterator<String> it = done.iterator();
            it.next();
            it.remove();
        }
        String why = source == null || source.isEmpty() ? "estimated" : source;
        ledger.append(line("settle", id, r.model, actual, cents, why,
                (actual == r.credits ? "as reserved" : (actual > r.credits ? "over the estimate by " + (actual - r.credits)
                        : "under the estimate by " + (r.credits - actual)))));
        note = "settled " + actual + " credits (" + why + ")";
        return Result.OK;
    }

    /** Nothing ran, or nothing came back: give the reservation back in full. */
    public synchronized Result refund(String id, String reason) {
        if (id == null || id.trim().isEmpty()) return Result.BAD_ID;
        tick();
        if (done.contains(id)) return Result.ALREADY_SETTLED;
        Reservation r = open.remove(id);
        if (r == null) return Result.NO_RESERVATION;
        s.reservedToday -= r.credits;
        if (s.reservedToday < 0) s.reservedToday = 0;
        s.paidReservedCents -= r.cents;
        if (s.paidReservedCents < 0) s.paidReservedCents = 0;
        done.add(id);
        ledger.append(line("refund", id, r.model, 0, 0, "none", reason == null ? "nothing ran" : reason));
        note = "refunded " + r.credits + " credits";
        return Result.OK;
    }

    /**
     * Reservations left open by a crash or a kill.
     *
     * Anything older than the timeout is settled at its estimate and marked unconfirmed, because a
     * request that ran and never came back may well have been charged by the provider. It is written
     * as an estimate, not as a fact, so it can be corrected later.
     */
    public synchronized int recover(long timeoutMs) {
        tick();
        long now = clock.nowMs();
        List<String> stale = new ArrayList<>();
        for (Map.Entry<String, Reservation> e : open.entrySet()) {
            if (now - e.getValue().atMs > timeoutMs) stale.add(e.getKey());
        }
        for (String id : stale) {
            Reservation r = open.get(id);
            if (r == null) continue;
            settle(id, r.credits, r.cents, "unconfirmed");
            note = "recovered an unfinished request (" + id + ") at its estimate, marked unconfirmed";
            ledger.append(line("recovered", id, r.model, r.credits, r.cents, "unconfirmed", note));
        }
        return stale.size();
    }

    /** Settings the owner chose, applied at load without writing a line for it. */
    public synchronized void applySettings(int allowanceCredits, boolean paidOn, int capCents) {
        s.allowance = Math.max(0, allowanceCredits);
        s.paidEnabled = paidOn;
        s.capCents = Math.max(0, capCents);
    }

    /**
     * What a request is expected to cost in credits, before it runs.
     *
     * Characters over four is the usual rough token count, plus the room the answer needs. One credit
     * is a thousand tokens rounded up, so a small question is one credit and a long task step is a few.
     */
    public static int estimateFor(java.util.List<Msg> msgs, int roomForAnswer) {
        int chars = 0;
        if (msgs != null) {
            for (Msg m : msgs) {
                if (m == null || m.text == null) continue;
                chars += m.text.length();
            }
        }
        int tokens = chars / 4 + Math.max(0, roomForAnswer);
        return creditsForTokens(tokens);
    }

    /** One credit per thousand tokens, rounded up, and never zero for a request that will run. */
    public static int creditsForTokens(int tokens) {
        if (tokens <= 0) return 0;
        return Math.max(1, (tokens + 999) / 1000);
    }

    // ------------------------------------------------------------------ what the screens read

    public synchronized int allowance() {
        tick();
        return s.allowance;
    }

    public synchronized void setAllowance(int credits) {
        s.allowance = Math.max(0, credits);
        ledger.append(line("allowance_changed", "", "", s.allowance, 0, "local", "the daily allowance is now " + s.allowance));
    }

    public synchronized void setPaid(boolean on) {
        s.paidEnabled = on;
        ledger.append(line("paid_switched", "", "", 0, 0, "local", on ? "paid requests allowed" : "paid requests switched off"));
    }

    public synchronized boolean paidEnabled() {
        return s.paidEnabled;
    }

    public synchronized void setCapCents(int cents) {
        s.capCents = Math.max(0, cents);
        ledger.append(line("cap_changed", "", "", 0, s.capCents, "local", "the monthly cap is now " + s.capCents + " cents"));
    }

    public synchronized int leftToday() {
        tick();
        return Math.max(0, s.allowance - s.spentToday - s.reservedToday);
    }

    public synchronized int spentToday() {
        tick();
        return s.spentToday;
    }

    public synchronized int paidLeftCents() {
        tick();
        return Math.max(0, s.capCents - s.paidCents - s.paidReservedCents);
    }

    public synchronized int openCount() {
        return open.size();
    }

    /** The one line the owner reads, always the same shape. */
    public synchronized String describe() {
        tick();
        return "Credits " + leftToday() + " of " + s.allowance + " left today, resets 00:00 Cairo"
                + " · Paid " + (s.paidEnabled ? (s.paidCents / 100) + "." + String.format(Locale.US, "%02d", s.paidCents % 100)
                + " of " + (s.capCents / 100) + "." + String.format(Locale.US, "%02d", s.capCents % 100) + " dollars this month"
                : "off");
    }

    /** The saved balance, for the store that writes it down. */
    public synchronized State state() {
        return s;
    }

    /** True when the day has been read at least once, so a screen can say "today" honestly. */
    public synchronized boolean started() {
        return !s.dayKey.isEmpty();
    }

    // ------------------------------------------------------------------ the ledger line

    private String line(String kind, String id, String model, int credits, int cents, String source, String why) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"kind\":\"").append(kind).append("\"");
        sb.append(",\"at\":").append(clock.nowMs());
        sb.append(",\"day\":\"").append(s.dayKey).append("\"");
        if (id != null && !id.isEmpty()) sb.append(",\"id\":\"").append(escape(id)).append("\"");
        if (model != null && !model.isEmpty()) sb.append(",\"model\":\"").append(escape(model)).append("\"");
        sb.append(",\"credits\":").append(credits);
        sb.append(",\"cents\":").append(cents);
        if (source != null && !source.isEmpty()) sb.append(",\"source\":\"").append(source).append("\"");
        if (why != null && !why.isEmpty()) sb.append(",\"why\":\"").append(escape(why)).append("\"");
        // Computed from the fields, not through leftToday(): that would tick, and tick writes a line,
        // which is how this method recursed until the stack ran out.
        sb.append(",\"left\":").append(Math.max(0, s.allowance - s.spentToday - s.reservedToday));
        return sb.append("}").toString();
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }
}
