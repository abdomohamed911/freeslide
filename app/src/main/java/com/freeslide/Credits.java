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

    /**
     * One line of the ledger, and the only thing this class writes down.
     *
     * The answer is whether the record is durably on disk. A reservation that was not recorded must
     * not run, because a request with no record of it is spending nobody can account for.
     */
    public interface Ledger {
        boolean append(String json);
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
        public long paidMicroUsd = 0;
        public long paidReservedMicroUsd = 0;
        public long lastSeenMs = 0;
        public int allowance = 1000;
        public boolean paidEnabled = false;
        public int capCents = 500;
        /**
         * Requests reserved but not yet settled, encoded as id|model|operation|credits|cents|at.
         *
         * They have to survive a restart, or a request that was running when the app was killed would
         * be forgotten instead of being settled at its estimate, which is the one thing the recovery
         * rule exists to prevent.
         */
        public java.util.List<String> held = new java.util.ArrayList<>();
        /** Requests settled at their estimate and still waiting for a provider number. */
        public java.util.List<String> pending = new java.util.ArrayList<>();
        /**
         * Requests already settled or refunded, so a duplicate is still refused after a restart.
         *
         * Bounded: the last few hundred are enough, and the ledger holds the whole history.
         */
        public java.util.List<String> done = new java.util.ArrayList<>();
    }

    /** What a reservation was asked for. */
    private static final class Reservation {
        final String id;
        final String model;
        final String operation;
        final int credits;
        final long microUsd;
        final long atMs;

        Reservation(String id, String model, String operation, int credits, long microUsd, long atMs) {
            this.id = id;
            this.model = model;
            this.operation = operation;
            this.credits = credits;
            this.microUsd = microUsd;
            this.atMs = atMs;
        }
    }

    public enum Result {
        OK, DUPLICATE, NO_CREDITS, OVER_CAP, PAID_OFF, NO_RESERVATION, ALREADY_SETTLED, BAD_ID,
        /** The ledger record could not be written to disk, so nothing may run. */
        NOT_RECORDED
    }

    private static final String ZONE = "Africa/Cairo";

    private final State s;
    private final Clock clock;
    private final Ledger ledger;
    private final LinkedHashMap<String, Reservation> open = new LinkedHashMap<>();
    private final LinkedHashSet<String> done = new LinkedHashSet<>();
    /** What each settled request was charged, so a pending one can be corrected later. */
    private final LinkedHashMap<String, Integer> settledCredits = new LinkedHashMap<>();
    private final LinkedHashMap<String, Long> settledMicroUsd = new LinkedHashMap<>();
    /** Requests settled at their estimate because the provider never said what it used. */
    private final LinkedHashSet<String> pending = new LinkedHashSet<>();
    private long txSeq = 0;
    private String note = "";

    public Credits(State state, Clock clock, Ledger ledger) {
        this.s = state == null ? new State() : state;
        this.clock = clock;
        this.ledger = ledger;
        if (this.s.held == null) this.s.held = new java.util.ArrayList<>();
        if (this.s.pending == null) this.s.pending = new java.util.ArrayList<>();
        if (this.s.done == null) this.s.done = new java.util.ArrayList<>();
        for (String id : this.s.done) if (id != null && !id.isEmpty()) done.add(id);
        for (String enc : new java.util.ArrayList<>(this.s.pending)) {
            String[] p = enc.split("\\|", -1);
            if (p.length < 3) continue;
            try {
                pending.add(p[0]);
                settledCredits.put(p[0], Integer.parseInt(p[1]));
                settledMicroUsd.put(p[0], Long.parseLong(p[2]));
            } catch (Throwable ignored) {
            }
        }
        for (String enc : new java.util.ArrayList<>(this.s.held)) {
            Reservation r = decode(enc);
            if (r != null) open.put(r.id, r);
        }
    }

    private static String encode(Reservation r) {
        return r.id + "|" + r.model + "|" + r.operation + "|" + r.credits + "|" + r.microUsd + "|" + r.atMs;
    }

    private static Reservation decode(String enc) {
        if (enc == null) return null;
        String[] p = enc.split("\\|", -1);
        if (p.length < 6) return null;
        try {
            return new Reservation(p[0], p[1], p[2], Integer.parseInt(p[3]), Long.parseLong(p[4]),
                    Long.parseLong(p[5]));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Keeps the saved list and the live map in step. */
    private void hold(Reservation r) {
        s.held.removeIf(enc -> enc != null && enc.startsWith(r.id + "|"));
        s.held.add(encode(r));
    }

    private void release(String id) {
        s.held.removeIf(enc -> enc != null && enc.startsWith(id + "|"));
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
            // The month is part of the same bookkeeping: a first read must set it too, or the month
            // rollover would never be seen and the paid budget would never start again.
            if (s.monthKey.isEmpty()) s.monthKey = monthKeyFor(now);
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
            // A record of the new day, so the ledger says which day the balance is on without waiting
            // for the next request. Without it a replay would still be on yesterday.
            ledger.append(line("day_opened", "", "", 0, 0, "local", "a new day started on " + today));
        }
        String month = monthKeyFor(now);
        if (s.monthKey.isEmpty()) {
            s.monthKey = month;
        } else if (!month.equals(s.monthKey) && month.compareTo(s.monthKey) > 0) {
            ledger.append(line("month_closed", "", "", 0, s.paidMicroUsd, "local",
                    s.monthKey + " closed with " + s.paidMicroUsd + " cents of " + s.capCents + " spent"));
            s.monthKey = month;
            s.paidMicroUsd = 0;
            s.paidReservedMicroUsd = 0;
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
    public synchronized Result reserve(String id, String model, String operation, int credits, long microUsd) {
        if (id == null || id.trim().isEmpty()) {
            note = "a request with no id was refused, because it could not be settled later";
            return Result.BAD_ID;
        }
        tick();
        if (open.containsKey(id) || done.contains(id)) {
            note = "request " + id + " was already reserved or settled, so it was not reserved again";
            ledger.append(line("reserve_refused", id, model, credits, microUsd, "local", note));
            return Result.DUPLICATE;
        }
        int ask = Math.max(0, credits);
        if (s.spentToday + s.reservedToday + ask > s.allowance) {
            note = "the daily allowance is spent: " + leftToday() + " of " + s.allowance
                    + " credits left and this needs " + ask;
            ledger.append(line("reserve_refused", id, model, ask, microUsd, "local", note));
            return Result.NO_CREDITS;
        }
        long microAsk = Math.max(0, microUsd);
        if (microAsk > 0) {
            if (!s.paidEnabled) {
                note = "paid requests are switched off, so nothing was spent";
                ledger.append(line("reserve_refused", id, model, ask, microAsk, "local", note));
                return Result.PAID_OFF;
            }
            long capMicro = s.capCents * 10_000L;
            if (s.paidMicroUsd + s.paidReservedMicroUsd + microAsk > capMicro) {
                note = "the monthly cap would be passed: " + Prices.dollars(capMicro - s.paidMicroUsd - s.paidReservedMicroUsd)
                        + " dollars left and this needs " + Prices.dollars(microAsk);
                ledger.append(line("reserve_refused", id, model, ask, microAsk, "local", note));
                return Result.OVER_CAP;
            }
        }
        Reservation made = new Reservation(id, model == null ? "" : model, operation == null ? "" : operation,
                ask, microAsk, clock.nowMs());
        open.put(id, made);
        hold(made);
        s.reservedToday += ask;
        s.paidReservedMicroUsd += microAsk;
        boolean written = ledger.append(line("reserve", id, model, ask, microAsk, "estimate",
                operation == null ? "" : operation));
        if (!written) {
            // The record is not durably on disk, so the request must not run. The reservation is taken
            // back out of the live state, so the balance in memory is exactly what it was before.
            open.remove(id);
            release(id);
            s.reservedToday -= ask;
            if (s.reservedToday < 0) s.reservedToday = 0;
            s.paidReservedMicroUsd -= microAsk;
            if (s.paidReservedMicroUsd < 0) s.paidReservedMicroUsd = 0;
            note = "the ledger could not be written, so request " + id + " was not reserved and will not run";
            return Result.NOT_RECORDED;
        }
        note = "reserved " + ask + " credits for " + (operation == null ? "a request" : operation);
        return Result.OK;
    }

    /**
     * Settle a reservation against what actually happened.
     *
     * source is "provider" when the provider reported usage, "estimated" when it did not, and the
     * ledger keeps that word so no estimate is ever read as a bill.
     */
    public synchronized Result settle(String id, int actualCredits, long actualMicroUsd, String source) {
        if (id == null || id.trim().isEmpty()) return Result.BAD_ID;
        tick();
        if (pending.contains(id)) {
            // It was settled at its estimate when the app came back, and the provider's number has
            // turned up now. The difference is applied once, through resolve(), so a late number
            // corrects the balance instead of being lost and instead of charging it twice.
            return resolve(id, actualCredits, actualMicroUsd, source);
        }
        if (done.contains(id)) {
            note = "request " + id + " was already settled, so the second settlement was refused";
            ledger.append(line("settle_refused", id, "", actualCredits, actualMicroUsd, "local", note));
            return Result.ALREADY_SETTLED;
        }
        Reservation r = open.remove(id);
        release(id);
        if (r == null) {
            note = "a settlement arrived for " + id + ", which was never reserved";
            ledger.append(line("settle_refused", id, "", actualCredits, actualMicroUsd, "local", note));
            return Result.NO_RESERVATION;
        }
        int actual = Math.max(0, actualCredits);
        long microUsd = Math.max(0, actualMicroUsd);
        s.reservedToday -= r.credits;
        if (s.reservedToday < 0) s.reservedToday = 0;
        s.paidReservedMicroUsd -= r.microUsd;
        if (s.paidReservedMicroUsd < 0) s.paidReservedMicroUsd = 0;
        s.spentToday += actual;
        s.paidMicroUsd += microUsd;
        remember(id);
        String why = source == null || source.isEmpty() ? "estimated" : source;
        settledCredits.put(id, actual);
        settledMicroUsd.put(id, microUsd);
        if ("unconfirmed".equals(why)) {
            pending.add(id);
            s.pending.removeIf(enc -> enc != null && enc.startsWith(id + "|"));
            s.pending.add(id + "|" + actual + "|" + microUsd);
        }
        String status = "unconfirmed".equals(why) ? "pending" : ("provider".equals(why) ? "confirmed" : "estimated");
        ledger.append(line("settle", id, r.model, actual, microUsd, why,
                (actual == r.credits ? "as reserved" : (actual > r.credits ? "over the estimate by " + (actual - r.credits)
                        : "under the estimate by " + (r.credits - actual))), 0, status, id));
        note = "settled " + actual + " credits (" + why + ")";
        return Result.OK;
    }

    /**
     * The provider never said what it used, so the request is settled at its estimate and left pending.
     *
     * This is the third state: not a refund, because a timeout is not proof that nothing was charged,
     * and not a confirmed charge, because no number came back. It stays in the ledger as pending until
     * something resolves it, and it is never presented as billing.
     */
    public synchronized Result settleUnknown(String id, String why) {
        if (id == null || id.trim().isEmpty()) return Result.BAD_ID;
        tick();
        Reservation r = open.get(id);
        if (r == null) {
            if (pending.contains(id) || done.contains(id)) return Result.ALREADY_SETTLED;
            return Result.NO_RESERVATION;
        }
        Result res = settle(id, r.credits, r.microUsd, "unconfirmed");
        if (res == Result.OK) {
            note = "settled at the estimate and left pending: " + (why == null ? "the provider said nothing" : why);
            ledger.append(line("pending", id, r.model, r.credits, r.microUsd, "unconfirmed", note, 0, "pending", id));
        }
        return res;
    }

    /**
     * A pending request is resolved later, when the provider's number turns up.
     *
     * The difference is applied once. A second resolution of the same id is refused, so a replay cannot
     * move the balance twice.
     */
    public synchronized Result resolve(String id, int actualCredits, int actualMicroUsd, String source) {
        return resolve(id, actualCredits, (long) actualMicroUsd, source);
    }

    public synchronized Result resolve(String id, int actualCredits, long actualMicroUsd, String source) {
        if (id == null || id.trim().isEmpty()) return Result.BAD_ID;
        tick();
        if (!pending.contains(id)) {
            note = "nothing is pending for " + id + ", so there was nothing to resolve";
            ledger.append(line("resolve_refused", id, "", actualCredits, actualMicroUsd, "local", note));
            return done.contains(id) ? Result.ALREADY_SETTLED : Result.NO_RESERVATION;
        }
        int was = settledCredits.containsKey(id) ? settledCredits.get(id) : 0;
        long wasMicro = settledMicroUsd.containsKey(id) ? settledMicroUsd.get(id) : 0L;
        int delta = Math.max(0, actualCredits) - was;
        long deltaMicro = Math.max(0L, actualMicroUsd) - wasMicro;
        s.spentToday += delta;
        s.paidMicroUsd += deltaMicro;
        settledCredits.put(id, Math.max(0, actualCredits));
        settledMicroUsd.put(id, Math.max(0L, actualMicroUsd));
        pending.remove(id);
        s.pending.removeIf(enc -> enc != null && enc.startsWith(id + "|"));
        ledger.append(line("resolve", id, "", delta, deltaMicro, source == null ? "provider" : source,
                "was " + was + ", now " + Math.max(0, actualCredits), 0, "confirmed", id));
        note = "resolved " + id + " at " + Math.max(0, actualCredits) + " credits";
        return Result.OK;
    }

    /** Ids still waiting for a provider number. */
    public synchronized int pendingCount() {
        return pending.size();
    }

    /** Nothing ran, or nothing came back: give the reservation back in full. */
    public synchronized Result refund(String id, String reason) {
        if (id == null || id.trim().isEmpty()) return Result.BAD_ID;
        tick();
        if (done.contains(id)) return Result.ALREADY_SETTLED;
        Reservation r = open.remove(id);
        release(id);
        if (r == null) return Result.NO_RESERVATION;
        s.reservedToday -= r.credits;
        if (s.reservedToday < 0) s.reservedToday = 0;
        s.paidReservedMicroUsd -= r.microUsd;
        if (s.paidReservedMicroUsd < 0) s.paidReservedMicroUsd = 0;
        remember(id);
        ledger.append(line("refund", id, r.model, 0, 0, "none",
                reason == null ? "nothing ran" : reason, 0, "refunded", id));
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
            settle(id, r.credits, r.microUsd, "unconfirmed");
            note = "recovered an unfinished request (" + id + ") at its estimate, marked unconfirmed";
            ledger.append(line("recovered", id, r.model, r.credits, r.microUsd, "unconfirmed", note, 0, "pending", id));
        }
        return stale.size();
    }

    /**
     * Keep a reservation whose ledger line was cut off mid-write.
     *
     * The request may have run, so the reservation is kept and the money it set aside stays set
     * aside; recovery settles it at its estimate and marks it unconfirmed. Never zero.
     */
    public static void keepUnconfirmed(State s, String id, String model, int credits, long microUsd, long atMs) {
        if (s == null || id == null || id.isEmpty()) return;
        s.held.removeIf(enc -> enc != null && enc.startsWith(id + "|"));
        s.held.add(id + "|" + (model == null ? "" : model) + "|" + "|" + Math.max(0, credits) + "|"
                + Math.max(0L, microUsd) + "|" + atMs);
        s.reservedToday += Math.max(0, credits);
        s.paidReservedMicroUsd += Math.max(0L, microUsd);
    }

    /**
     * Keep a charge whose ledger line was cut off mid-write.
     *
     * It is counted, because a charge that may have happened must not become zero, and it is marked
     * pending, because no provider number has been seen for it.
     */
    public static void keepCharge(State s, String id, int credits, long microUsd) {
        if (s == null) return;
        s.spentToday += Math.max(0, credits);
        s.paidMicroUsd += Math.max(0L, microUsd);
        if (id != null && !id.isEmpty()) {
            s.pending.removeIf(enc -> enc != null && enc.startsWith(id + "|"));
            s.pending.add(id + "|" + Math.max(0, credits) + "|" + Math.max(0L, microUsd));
        }
    }

    /** Remember a settled or refunded id, and keep the list to a workable size. */
    private void remember(String id) {
        done.add(id);
        if (s.done != null) {
            s.done.remove(id);
            s.done.add(id);
            while (s.done.size() > 500) s.done.remove(0);
        }
        while (done.size() > 500) {
            java.util.Iterator<String> it = done.iterator();
            it.next();
            it.remove();
        }
    }

    /** Settings the owner chose, applied at load without writing a line for it. */
    public synchronized void applySettings(int allowanceCredits, boolean paidOn, int capCents) {
        s.allowance = clampAllowance(allowanceCredits);
        s.paidEnabled = paidOn;
        s.capCents = clampCap(capCents);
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

    /** A day's allowance, clamped to something a person could mean: never negative, never absurd. */
    public static int clampAllowance(int credits) {
        return Math.max(0, Math.min(100_000, credits));
    }

    /** A monthly cap in cents, clamped the same way. */
    public static int clampCap(int cents) {
        return Math.max(0, Math.min(100_000, cents));
    }

    public synchronized void setAllowance(int credits) {
        s.allowance = clampAllowance(credits);
        ledger.append(line("allowance_changed", "", "", s.allowance, 0, "local", "the daily allowance is now " + s.allowance));
    }

    public synchronized void setPaid(boolean on) {
        s.paidEnabled = on;
        ledger.append(line("paid_switched", "", "", 0, 0L, "local", on ? "paid requests allowed" : "paid requests switched off"));
    }

    public synchronized boolean paidEnabled() {
        return s.paidEnabled;
    }

    public synchronized void setCapCents(int capCents) {
        s.capCents = clampCap(capCents);
        ledger.append(line("cap_changed", "", "", 0, s.capCents * 10_000L, "local", "the monthly cap is now " + s.capCents + " cents"));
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
        long capMicro = s.capCents * 10_000L;
        long left = capMicro - s.paidMicroUsd - s.paidReservedMicroUsd;
        return (int) Math.max(0L, left / 10_000L);
    }

    public synchronized int openCount() {
        return open.size();
    }

    /** The one line the owner reads, always the same shape. */
    public synchronized String describe() {
        tick();
        long capMicro = s.capCents * 10_000L;
        return "Credits " + leftToday() + " of " + s.allowance + " left today, resets 00:00 Cairo"
                + " · Paid " + (s.paidEnabled
                ? Prices.dollars(s.paidMicroUsd) + " of " + Prices.dollars(capMicro) + " dollars this month"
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

    // ------------------------------------------------------------------ rebuilding from the ledger

    /**
     * A balance rebuilt from the ledger alone.
     *
     * The snapshot is an optimisation: if it is missing, unreadable or torn, the ledger is replayed
     * instead. The replay is deterministic and takes each line once, so it cannot duplicate a
     * transaction, and a corrupt snapshot therefore cannot create or destroy credits.
     */
    public static State replay(java.util.List<String> lines) {
        State s = new State();
        // id -> credits, micro-dollars, the time it was made, the model and what it was for.
        java.util.LinkedHashMap<String, String[]> held = new java.util.LinkedHashMap<>();
        java.util.LinkedHashSet<String> done = new java.util.LinkedHashSet<>();
        String day = "";
        int spent = 0;
        long paid = 0;
        long last = 0;
        if (lines != null) {
            for (String l : lines) {
                if (l == null || !l.startsWith("{")) continue;
                String kind = field(l, "kind");
                if (kind == null) continue;
                String d = field(l, "day");
                // The day only moves forward, exactly as the live path refuses a date that is earlier.
                if (d != null && !d.isEmpty() && !d.equals(day) && (day.isEmpty() || d.compareTo(day) > 0)) {
                    day = d;
                    spent = 0;
                }
                int credits = number(l, "credits");
                long microUsd = numberLong(l, "microUsd");
                String id = field(l, "id");
                long at = numberLong(l, "at");
                if (at > last) last = at;
                if (kind.equals("reserve")) {
                    if (id != null) {
                        held.put(id, new String[] {"" + credits, "" + microUsd, "" + at,
                                nz(field(l, "model")), nz(field(l, "why"))});
                    }
                } else if (kind.equals("settle")) {
                    spent += credits;
                    paid += microUsd;
                    if (id != null) {
                        if ("unconfirmed".equals(field(l, "source"))) {
                            s.pending.removeIf(enc -> enc != null && enc.startsWith(id + "|"));
                            s.pending.add(id + "|" + credits + "|" + microUsd);
                        }
                        held.remove(id);
                        done.add(id);
                    }
                } else if (kind.equals("resolve")) {
                    spent += credits;
                    paid += microUsd;
                    if (id != null) {
                        s.pending.removeIf(enc -> enc != null && enc.startsWith(id + "|"));
                        done.add(id);
                    }
                } else if (kind.equals("recovered")) {
                    // A marker, not a charge: the settle line that came with it already counted it.
                    if (id != null && !hasPending(s, id)) {
                        s.pending.add(id + "|" + credits + "|" + microUsd);
                    }
                    if (id != null) done.add(id);
                } else if (kind.equals("refund")) {
                    if (id != null) {
                        held.remove(id);
                        done.add(id);
                    }
                } else if (kind.equals("month_closed")) {
                    paid = 0;
                }
            }
        }
        s.dayKey = day;
        s.spentToday = Math.max(0, spent);
        s.paidMicroUsd = Math.max(0L, paid);
        s.monthKey = last > 0 ? monthKeyFor(last) : "";
        s.lastSeenMs = last;
        // The reservations that are still open, with the money inside them.
        s.held = new java.util.ArrayList<>();
        int reserved = 0;
        long reservedMicro = 0;
        for (java.util.Map.Entry<String, String[]> e : held.entrySet()) {
            String[] v = e.getValue();
            s.held.add(e.getKey() + "|" + v[3] + "|" + v[4] + "|" + v[0] + "|" + v[1] + "|" + v[2]);
            long at = parseLong(v[2]);
            // The live path zeroes the day's held credits when the day turns over, and the month's
            // paid hold when the month turns over. The replay counts the same way, so a reservation
            // made yesterday is still open but no longer part of today's hold.
            if (dayKeyFor(at).equals(day)) reserved += parseLong(v[0]);
            if (monthKeyFor(at).equals(s.monthKey)) reservedMicro += parseLong(v[1]);
        }
        s.reservedToday = reserved;
        s.paidReservedMicroUsd = reservedMicro;
        s.done = new java.util.ArrayList<>(done);
        while (s.done.size() > 500) s.done.remove(0);
        return s;
    }

    private static long parseLong(String v) {
        try {
            return Long.parseLong(v == null ? "" : v.trim());
        } catch (Throwable t) {
            return 0L;
        }
    }

    private static boolean hasPending(State s, String id) {
        for (String enc : s.pending) if (enc != null && enc.startsWith(id + "|")) return true;
        return false;
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }

    /** The string value of a field in one of our own ledger lines. */
    static String field(String json, String name) {
        String key = "\"" + name + "\":\"";
        int i = json.indexOf(key);
        if (i < 0) return null;
        int from = i + key.length();
        StringBuilder sb = new StringBuilder();
        for (int j = from; j < json.length(); j++) {
            char c = json.charAt(j);
            if (c == '\\' && j + 1 < json.length()) {
                sb.append(json.charAt(++j));
                continue;
            }
            if (c == '"') break;
            sb.append(c);
        }
        return sb.toString();
    }

    /** The numeric value of a field that can be large, such as micro-dollars. */
    static long numberLong(String json, String name) {
        String key = "\"" + name + "\":";
        int i = json.indexOf(key);
        if (i < 0) return 0;
        int j = i + key.length();
        StringBuilder sb = new StringBuilder();
        while (j < json.length()) {
            char c = json.charAt(j);
            if (c == '-' || (c >= '0' && c <= '9')) {
                sb.append(c);
                j++;
            } else {
                break;
            }
        }
        try {
            return Long.parseLong(sb.toString());
        } catch (Throwable t) {
            return 0;
        }
    }

    /** The numeric value of a field in one of our own ledger lines, 0 when it is not there. */
    static int number(String json, String name) {
        String key = "\"" + name + "\":";
        int i = json.indexOf(key);
        if (i < 0) return 0;
        int j = i + key.length();
        StringBuilder sb = new StringBuilder();
        while (j < json.length()) {
            char c = json.charAt(j);
            if (c == '-' || (c >= '0' && c <= '9')) {
                sb.append(c);
                j++;
            } else {
                break;
            }
        }
        try {
            return Integer.parseInt(sb.toString());
        } catch (Throwable t) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ the ledger line

    private String line(String kind, String id, String model, int credits, long microUsd, String source, String why) {
        return line(kind, id, model, credits, microUsd, source, why, 0, "", id);
    }

    /**
     * One ledger record.
     *
     * The fields are the ones an audit needs: a transaction id of its own, the request id, the kind,
     * the amount in credits and cents, the time, the Cairo day key, the model and provider, the
     * reservation it belongs to, its status, and the token count when the provider gave one. Never the
     * prompt text and never a key.
     */
    private String line(String kind, String id, String model, int credits, long microUsd, String source,
                        String why, int tokens, String status, String reservation) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"tx\":\"").append(kind).append('-').append(clock.nowMs()).append('-').append(++txSeq).append("\"");
        sb.append(",\"kind\":\"").append(kind).append("\"");
        sb.append(",\"at\":").append(clock.nowMs());
        sb.append(",\"day\":\"").append(s.dayKey).append("\"");
        if (id != null && !id.isEmpty()) sb.append(",\"id\":\"").append(escape(id)).append("\"");
        if (reservation != null && !reservation.isEmpty()) {
            sb.append(",\"reservation\":\"").append(escape(reservation)).append("\"");
        }
        if (model != null && !model.isEmpty()) sb.append(",\"model\":\"").append(escape(model)).append("\"");
        sb.append(",\"provider\":\"").append(escape(providerOf(model))).append("\"");
        sb.append(",\"credits\":").append(credits);
        sb.append(",\"microUsd\":").append(microUsd);
        if (tokens > 0) sb.append(",\"tokens\":").append(tokens);
        if (source != null && !source.isEmpty()) sb.append(",\"source\":\"").append(source).append("\"");
        if (status != null && !status.isEmpty()) sb.append(",\"status\":\"").append(status).append("\"");
        if (why != null && !why.isEmpty()) sb.append(",\"why\":\"").append(escape(why)).append("\"");
        // Computed from the fields, not through leftToday(): that would tick, and tick writes a line,
        // which is how this method recursed until the stack ran out.
        sb.append(",\"left\":").append(Math.max(0, s.allowance - s.spentToday - s.reservedToday));
        return sb.append("}").toString();
    }

    /** Which provider a model name belongs to, for the audit trail only. */
    static String providerOf(String model) {
        if (model == null) return "";
        String m = model.toLowerCase(Locale.US);
        if (m.startsWith("gemini")) return "gemini";
        if (m.contains("/")) return "openrouter";
        if (m.contains("gpt") || m.contains("o1") || m.contains("o3")) return "openai";
        return "";
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }
}
