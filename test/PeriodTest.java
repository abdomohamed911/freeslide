import com.freeslide.CreditFiles;
import com.freeslide.Credits;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Two accounting periods: the month that rolls over, and the day a reservation belongs to.
 *
 * The first case: December's paid spend must not become January's. A crash in the middle of the
 * rollover must leave January's budget whole, and December's history in the ledger.
 *
 * The second case: a reservation made on the 29th, recovered on the 30th and corrected later belongs to
 * the 29th all the way through. A late correction of a closed day must not move today's allowance.
 */
public class PeriodTest {

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (ok) {
            System.out.println("ok " + what + ": " + detail);
        } else {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    static final class Clock implements Credits.Clock {
        long now;

        Clock(long start) {
            now = start;
        }

        public long nowMs() {
            return now;
        }
    }

    static final class Book implements Credits.Ledger {
        final List<String> lines = new ArrayList<>();

        public boolean append(String json) {
            lines.add(json);
            return true;
        }

        String text() {
            StringBuilder sb = new StringBuilder();
            for (String l : lines) sb.append(l).append('\n');
            return sb.toString();
        }
    }

    static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();
    }

    public static void main(String[] a) {
        // ---------------------------------------------------------------- 1. the month rollover
        {
            Clock c = new Clock(at(2026, 12, 31, 23, 50));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("dec1", "m", "model call", 10, 100_000L);
            k.settle("dec1", 10, 100_000L, "provider");
            check("December has paid spend", k.state().paidMicroUsd == 100_000L,
                    "paid " + k.state().paidMicroUsd);

            String before = b.text();
            int linesBefore = b.lines.size();
            c.now = at(2027, 1, 1, 0, 5);
            k.leftToday();
            int written = b.lines.size() - linesBefore;
            check("the rollover writes more than one record", written >= 2, written + " records");
            check("January starts with no paid spend", k.state().paidMicroUsd == 0,
                    "paid " + k.state().paidMicroUsd);

            // A crash after every single record the rollover wrote, including exactly between the day
            // and the month records.
            for (int i = 0; i <= written; i++) {
                StringBuilder led = new StringBuilder(before);
                for (int j = 0; j < i; j++) led.append(b.lines.get(linesBefore + j)).append('\n');
                CreditFiles.Loaded r = CreditFiles.load("", false, led.toString(), true, c.now);
                check("after " + i + " rollover record(s): the ledger loads",
                        r.kind == CreditFiles.Kind.LEDGER && r.state != null, "kind " + r.kind);
                if (r.state == null) continue;
                // Loading the same ledger twice must give the same answer, before anything is built on it.
                CreditFiles.Loaded again = CreditFiles.load("", false, led.toString(), true, c.now);
                check("after " + i + " rollover record(s): loading again changes nothing",
                        again.state != null && again.state.paidMicroUsd == r.state.paidMicroUsd
                                && again.state.spentToday == r.state.spentToday,
                        "paid " + (again.state == null ? "null" : "" + again.state.paidMicroUsd)
                                + " vs " + r.state.paidMicroUsd);
                // A restart finishes whatever the crash interrupted, and January's books start clean.
                final long[] clock0 = {c.now};
                Credits restarted = new Credits(r.state, () -> clock0[0], json -> true);
                restarted.applySettings(1000, true, 500);
                restarted.leftToday();
                check("after " + i + " rollover record(s): January's paid spend is zero",
                        restarted.state().paidMicroUsd == 0, "paid " + restarted.state().paidMicroUsd);
                check("after " + i + " rollover record(s): January's allowance is whole",
                        restarted.state().spentToday == 0, "spent " + restarted.state().spentToday);
                check("after " + i + " rollover record(s): December's charge is still in the ledger",
                        led.toString().contains("\"id\":\"dec1\""), "kept");
                // And a fresh request in January is paid for out of January, not December.
                check("after " + i + " rollover record(s): a January request sees the full budget",
                        restarted.paidLeftCents() == 500, "left " + restarted.paidLeftCents());
            }
        }

        // ---------------------------------------------------------------- 2. the reservation's period
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 15, 60_000L);
            check("the reservation is on the 29th", k.state().dayKey.equals("2026-12-29"), k.state().dayKey);

            c.now = at(2026, 12, 30, 12, 0);
            k.leftToday();
            check("the 30th starts clean", k.state().spentToday == 0, "spent " + k.state().spentToday);
            k.recover(10 * 60 * 1000);
            check("recovery does not charge the 30th for the 29th's request",
                    k.state().spentToday == 0, "spent " + k.state().spentToday);
            check("the money is still December's, because the month has not changed",
                    k.state().paidMicroUsd == 60_000L, "paid " + k.state().paidMicroUsd);

            k.resolve("r1", 5, 20_000L, "provider");
            check("the late number does not touch the 30th", k.state().spentToday == 0,
                    "spent " + k.state().spentToday);
            check("and the correction lands in December too", k.state().paidMicroUsd == 20_000L,
                    "paid " + k.state().paidMicroUsd);
            check("the 30th still has its whole allowance", k.leftToday() == 1000, "left " + k.leftToday());

            // The reloaded state must be the live state, exactly.
            CreditFiles.Loaded r = CreditFiles.load("", false, b.text(), true, c.now);
            check("the reloaded spend matches the live spend", r.state != null
                    && r.state.spentToday == k.state().spentToday,
                    (r.state == null ? "null" : "" + r.state.spentToday) + " vs " + k.state().spentToday);
            check("the reloaded paid spend matches the live paid spend", r.state != null
                    && r.state.paidMicroUsd == k.state().paidMicroUsd,
                    (r.state == null ? "null" : "" + r.state.paidMicroUsd) + " vs " + k.state().paidMicroUsd);
            check("the reloaded hold matches", r.state != null
                    && r.state.reservedToday == k.state().reservedToday
                    && r.state.paidReservedMicroUsd == k.state().paidReservedMicroUsd,
                    r.state == null ? "null" : "hold " + r.state.reservedToday);
            check("the reloaded day is the 30th", r.state != null && r.state.dayKey.equals("2026-12-30"),
                    r.state == null ? "null" : r.state.dayKey);
            check("the 29th's history is preserved", b.text().contains("\"day\":\"2026-12-29\""), "kept");

            // Resolving twice cannot double charge.
            Credits again = new Credits(r.state, c, b);
            again.applySettings(1000, true, 500);
            check("a second resolution is refused",
                    again.resolve("r1", 5, 20_000L, "provider") != Credits.Result.OK, "refused");
            check("and it does not move the 30th", again.spentToday() == 0, "spent " + again.spentToday());
        }

        // ---------------------------------------------------------------- 3. the same, across a month
        {
            Clock c = new Clock(at(2026, 12, 31, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("dec2", "m", "model call", 15, 60_000L);
            c.now = at(2027, 1, 2, 12, 0);
            k.leftToday();
            k.recover(10 * 60 * 1000);
            k.resolve("dec2", 5, 20_000L, "provider");
            check("a December request recovered in January charges nothing in January",
                    k.state().paidMicroUsd == 0, "paid " + k.state().paidMicroUsd);
            check("and nothing to January's credits", k.state().spentToday == 0,
                    "spent " + k.state().spentToday);
            CreditFiles.Loaded r = CreditFiles.load("", false, b.text(), true, c.now);
            check("the reload agrees", r.state != null && r.state.paidMicroUsd == k.state().paidMicroUsd
                    && r.state.spentToday == k.state().spentToday,
                    r.state == null ? "null" : "paid " + r.state.paidMicroUsd + " spent " + r.state.spentToday);
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
