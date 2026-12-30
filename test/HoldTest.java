import com.freeslide.CreditFiles;
import com.freeslide.Credits;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The hold rules, exactly as he wrote them, and the six reproduced bugs.
 *
 * A hold is an unresolved accounting fact: something may have been spent and the amount is not known.
 * It blocks work, it adds nothing to the spent totals, it is never turned into a charge, and it is
 * released by the reset that covers it.
 */
public class HoldTest {
    /** The day these records belong to, so the loader cannot read them against another today. */
    static final long NOW = at(2026, 12, 29, 12, 0);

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

        void advance(long ms) {
            now += ms;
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

    static Credits fresh(Clock c, Book b) {
        Credits k = new Credits(new Credits.State(), c, b);
        k.applySettings(1000, true, 500);
        return k;
    }

    public static void main(String[] a) {
        // BUG 1. A resolution below the estimate is a negative delta, and the ledger still loads.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = fresh(c, b);
            k.reserve("r1", "m", "model call", 40, 300_000L);
            k.settleUnknown("r1", "no usage");
            c.advance(1000);
            k.resolve("r1", 10, 70_000L, "provider");
            String led = b.text();
            check("the correction is written as a negative difference", led.contains("\"credits\":-30"), "written");
            CreditFiles.Loaded r = CreditFiles.load("", false, led, true, NOW);
            check("the ledger with a negative correction still loads", r.kind == CreditFiles.Kind.LEDGER,
                    "kind " + r.kind);
            check("and the spend is the corrected number", r.state != null && r.state.spentToday == 10,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("and the money is corrected too", r.state != null && r.state.paidMicroUsd == 70_000L,
                    r.state == null ? "null" : "paid " + r.state.paidMicroUsd);
            String reserveLine = null;
            for (String line : led.split("\n")) if (line.contains("\"kind\":\"reserve\"")) reserveLine = line;
            check("a negative amount is refused on any other record",
                    reserveLine != null
                            && CreditFiles.invalid(reserveLine.replace("\"credits\":40", "\"credits\":-40")) != null,
                    "refused");
        }

        // BUG 2. A complete final record with no line ending must not be appended onto.
        {
            String rec = "{\"kind\":\"settle\",\"id\":\"a\",\"at\":1,\"day\":\"2026-12-29\",\"credits\":10,\"microUsd\":0}";
            String next = "{\"kind\":\"settle\",\"id\":\"b\",\"at\":2,\"day\":\"2026-12-29\",\"credits\":5,\"microUsd\":0}";
            CreditFiles.Append plan = CreditFiles.beforeAppend(rec, next, 3);
            check("a ledger with no line ending is rewritten before the append", plan.text != null, "rewritten");
            check("and the two records are on separate lines",
                    plan.text != null && plan.text.split("\n").length == 2, plan.text == null ? "null" : "two lines");
            CreditFiles.Loaded r = CreditFiles.load("", false, plan.text, true, NOW);
            check("both records load", r.kind == CreditFiles.Kind.LEDGER && r.state != null
                    && r.state.spentToday == 15, r.state == null ? "null" : "spent " + r.state.spentToday);
        }

        // BUG 3. A number cut in half is not a number.
        {
            check("a number with nothing after it is not complete",
                    !CreditFiles.numberComplete("{\"kind\":\"settle\",\"credits\":1", "credits"), "incomplete");
            check("a number followed by a comma is complete",
                    CreditFiles.numberComplete("{\"kind\":\"settle\",\"credits\":15,", "credits"), "complete");
            check("a number followed by the closing brace is complete",
                    CreditFiles.numberComplete("{\"credits\":15}", "credits"), "complete");
            // End to end: a reservation of 40 cut after the 4 must not become a reservation of 4.
            String frag = "{\"kind\":\"reserve\",\"id\":\"r1\",\"at\":1,\"day\":\"2026-12-29\",\"model\":\"m\","
                    + "\"credits\":4";
            CreditFiles.Loaded r = CreditFiles.load("", false, frag + "\n", true, NOW);
            check("a reservation cut inside its amount is not a reservation of the cut number",
                    r.state != null && r.state.held.isEmpty(), r.state == null ? "null" : "held " + r.state.held);
            check("it holds the day instead", r.state != null && r.state.holdDay,
                    r.state == null ? "null" : "holdDay " + r.state.holdDay);
        }

        // BUG 4. A hold is never turned into a charge by recovery, however long it sits.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = fresh(c, b);
            k.setHold(true, true, "an amount is not known");
            c.advance(24L * 60 * 60 * 1000);
            check("recovery does not charge a hold", k.recover(0) == 0, "no charge");
            check("the spend is still nothing", k.spentToday() == 0, "spent " + k.spentToday());
            check("and nothing is reserved for it", k.state().reservedToday == 0,
                    "reserved " + k.state().reservedToday);
            check("the hold is still on the day", k.heldDay(), "held");
            check("and on the month", k.heldMonth(), "held");
        }

        // BUG 5. A torn settlement with an incomplete amount or id creates no charge.
        {
            String frag = "{\"kind\":\"settle\",\"id\":\"x1\",\"at\":1,\"day\":\"2026-12-29\",\"credits\":9";
            CreditFiles.Loaded r = CreditFiles.load("", false, frag + "\n", true, NOW);
            check("a settlement with a cut amount charges nothing", r.state != null && r.state.spentToday == 0,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("and it is not made pending", r.state != null && r.state.pending.isEmpty(),
                    r.state == null ? "null" : "pending " + r.state.pending);
            String noId = "{\"kind\":\"settle\",\"id\":\"x";
            CreditFiles.Loaded r2 = CreditFiles.load("", false, noId + "\n", true, NOW);
            check("a settlement with a cut id charges nothing", r2.state != null && r2.state.spentToday == 0,
                    r2.state == null ? "null" : "spent " + r2.state.spentToday);
            check("and no request is guessed from a partial id", r2.state != null && r2.state.pending.isEmpty(),
                    r2.state == null ? "null" : "pending " + r2.state.pending);
        }

        // BUG 6. Recovery uses the owner's settings, and a hold is not sized by a default.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(37, false, 12);
            k.reserve("r1", "m", "model call", 5, 0);
            c.advance(11 * 60 * 1000);
            k.recover(10 * 60 * 1000);
            check("the recovered charge is the reservation's own estimate", k.spentToday() == 5,
                    "spent " + k.spentToday());
            check("and the allowance is the owner's, not the default", k.allowance() == 37,
                    "allowance " + k.allowance());
            CreditFiles.Loaded r = CreditFiles.load("", false, b.text(), true, NOW);
            check("a load of that ledger keeps the owner's numbers out of it", r.state != null
                    && r.state.spentToday == 5 && r.state.allowance == 1000,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("and the settings are applied by the store afterwards, not by the replay",
                    r.state != null && r.state.allowance != 37, "default in the file");
        }

        // The hold rules themselves.
        {
            Clock c = new Clock(at(2026, 12, 29, 23, 50));
            Book b = new Book();
            Credits k = fresh(c, b);
            k.setHold(true, true, "unknown");
            check("a held day refuses a free request",
                    k.reserve("a", "m", "model call", 1, 0) == Credits.Result.NO_CREDITS, "refused");
            check("a held day refuses a paid request too",
                    k.reserve("b", "m", "model call", 1, 1000L) == Credits.Result.NO_CREDITS, "refused");
            check("the hold added nothing to the spend", k.spentToday() == 0, "spent " + k.spentToday());
            check("and nothing to the paid spend", k.state().paidMicroUsd == 0, "paid");
            // Midnight releases the day, and only the day.
            c.advance(20 * 60 * 1000);
            k.leftToday();
            check("midnight releases the daily hold", !k.heldDay(), "released");
            check("midnight does not release the monthly hold", k.heldMonth(), "still held");
            check("a free request runs again", k.reserve("c", "m", "model call", 1, 0) == Credits.Result.OK, "ok");
            check("a paid request is still held",
                    k.reserve("d", "m", "model call", 1, 1000L) == Credits.Result.PAID_OFF, "refused");
            // The month reset releases the monthly hold.
            c.advance(2L * 24 * 60 * 60 * 1000);
            k.leftToday();
            check("the month reset releases the monthly hold", !k.heldMonth(), "released");
            check("and a paid request runs again", k.reserve("e", "m", "model call", 1, 1000L) == Credits.Result.OK, "ok");
            check("the holds survived in the ledger", b.text().contains("\"kind\":\"hold\"")
                    && b.text().contains("\"kind\":\"hold_released\""), "written");
        }

        // A hold survives a restart.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = fresh(c, b);
            k.setHold(false, true, "unknown paid amount");
            CreditFiles.Loaded r = CreditFiles.load(CreditFiles.snapshot(k.state()), true, b.text(), true, NOW);
            Credits after = new Credits(r.state, c, b);
            check("the monthly hold survives a restart", after.heldMonth(), "held");
            check("the daily hold is not set", !after.heldDay(), "not held");
        }

        // A late number is applied once, to the day and the month the request was made in.
        {
            Clock c = new Clock(at(2026, 12, 29, 23, 50));
            Book b = new Book();
            Credits k = fresh(c, b);
            k.reserve("late", "m", "model call", 40, 100_000L);
            k.settleUnknown("late", "no usage");
            c.advance(20 * 60 * 1000);      // the day turns over
            k.leftToday();
            check("the new day starts clean", k.spentToday() == 0, "spent " + k.spentToday());
            k.resolve("late", 25, 60_000L, "provider");
            check("a late number does not charge today", k.spentToday() == 0, "spent " + k.spentToday());
            check("and it is applied once, not twice", k.state().paidMicroUsd == 60_000L,
                    "paid " + k.state().paidMicroUsd);
            CreditFiles.Loaded r = CreditFiles.load("", false, b.text(), true, NOW);
            check("the ledger agrees after a restart", r.state != null && r.state.spentToday == 0,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("and the correction is written against its own day",
                    b.text().contains("\"kind\":\"resolve\"") && b.text().contains("2026-12-29"), "own day");
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
