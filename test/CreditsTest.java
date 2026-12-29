import com.freeslide.Credits;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** The credit ledger: the ten tests the design says it needs before it can be trusted. */
public class CreditsTest {

    private static int passed = 0, failed = 0;

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + what + (detail.isEmpty() ? "" : ": " + detail));
        } else {
            failed++;
            System.out.println("  FAIL  " + what + (detail.isEmpty() ? "" : ": " + detail));
        }
    }

    private static void check(String what, boolean ok) {
        check(what, ok, "");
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

        void set(long ms) {
            now = ms;
        }
    }

    static final class Book implements Credits.Ledger {
        final List<String> lines = new ArrayList<>();

        public void append(String json) {
            lines.add(json);
        }

        boolean has(String needle) {
            for (String l : lines) if (l.contains(needle)) return true;
            return false;
        }

        int count(String needle) {
            int n = 0;
            for (String l : lines) if (l.contains(needle)) n++;
            return n;
        }
    }

    private static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();
    }

    public static void main(String[] args) {
        System.out.println("-- CreditsTest");

        // 1. A reservation settled under its estimate gives the difference back.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            check("a reservation is accepted when there is room",
                    k.reserve("r1", "m", "step", 100, 0) == Credits.Result.OK);
            check("the estimate is held while the request runs", k.leftToday() == 900, "left " + k.leftToday());
            check("settling under the estimate is accepted",
                    k.settle("r1", 60, 0, "provider") == Credits.Result.OK);
            check("the difference comes back", k.leftToday() == 940, "left " + k.leftToday());
            check("the spend is the provider's number", k.spentToday() == 60, "spent " + k.spentToday());
            check("the ledger keeps the source of the number", b.has("\"source\":\"provider\""));
            check("the ledger has one reserve and one settle", b.count("\"kind\":\"reserve\"") == 1 && b.count("\"kind\":\"settle\"") == 1);
        }

        // 2. Settling over the estimate charges more.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("r1", "m", "step", 50, 0);
            k.settle("r1", 120, 0, "provider");
            check("settling over the estimate is charged in full", k.spentToday() == 120, "spent " + k.spentToday());
            check("the balance follows the charge", k.leftToday() == 880, "left " + k.leftToday());
            check("the ledger says it went over the estimate", b.has("over the estimate"));
        }

        // 3. A refund after a failure costs nothing.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("r1", "m", "step", 80, 0);
            check("a refund is accepted", k.refund("r1", "the call failed") == Credits.Result.OK);
            check("a refunded request costs nothing", k.spentToday() == 0 && k.leftToday() == 1000,
                    "spent " + k.spentToday() + " left " + k.leftToday());
            check("the ledger has the refund", b.has("\"kind\":\"refund\""));
        }

        // 4 and 5. No second settlement, and no settlement without a reservation.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("r1", "m", "step", 10, 0);
            k.settle("r1", 10, 0, "provider");
            check("a second settlement for one id is refused",
                    k.settle("r1", 10, 0, "provider") == Credits.Result.ALREADY_SETTLED);
            check("the second settlement does not charge", k.spentToday() == 10, "spent " + k.spentToday());
            check("a settlement with no reservation is refused",
                    k.settle("never-reserved", 5, 0, "provider") == Credits.Result.NO_RESERVATION);
            check("the refusal is in the ledger", b.has("settle_refused"));
            check("a reservation with no id is refused",
                    k.reserve("", "m", "step", 1, 0) == Credits.Result.BAD_ID);
        }

        // 6. The same id cannot be reserved twice, which is the retry hole.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("r1", "m", "step", 10, 0);
            check("a duplicate reservation is refused", k.reserve("r1", "m", "step", 10, 0) == Credits.Result.DUPLICATE);
            check("a duplicate does not hold a second estimate", k.leftToday() == 990, "left " + k.leftToday());
            k.settle("r1", 10, 0, "provider");
            check("an id that was settled cannot be reserved again",
                    k.reserve("r1", "m", "step", 10, 0) == Credits.Result.DUPLICATE);
        }

        // 7. A reservation left open by a crash is settled at its estimate, marked unconfirmed.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("crashed", "m", "step", 40, 0);
            c.advance(2 * 60 * 1000);
            check("a young reservation is left alone", k.recover(10 * 60 * 1000) == 0);
            c.advance(20 * 60 * 1000);
            check("a stale reservation is recovered", k.recover(10 * 60 * 1000) == 1);
            check("the recovered request is charged at its estimate", k.spentToday() == 40, "spent " + k.spentToday());
            check("the ledger marks it unconfirmed", b.has("\"source\":\"unconfirmed\""));
            check("nothing is left open", k.openCount() == 0);
        }

        // 8. The day resets once, on the Cairo date, however long the phone was off.
        {
            Clock c = new Clock(at(2026, 12, 29, 23, 50));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("r1", "m", "step", 300, 0);
            k.settle("r1", 300, 0, "provider");
            check("the spend is on today", k.spentToday() == 300 && k.leftToday() == 700,
                    "spent " + k.spentToday() + " left " + k.leftToday());
            c.set(at(2026, 12, 29, 23, 59));
            check("the same day does not reset", k.leftToday() == 700, "left " + k.leftToday());
            c.set(at(2026, 12, 30, 0, 1));
            check("the next day opens the full allowance", k.leftToday() == 1000, "left " + k.leftToday());
            check("the closed day is written down", b.has("day_closed"));
            c.set(at(2027, 1, 2, 9, 0));
            check("a phone that was off for days still resets once", k.leftToday() == 1000, "left " + k.leftToday());
        }

        // 9. The clock cannot be used to get a second allowance.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("r1", "m", "step", 400, 0);
            k.settle("r1", 400, 0, "provider");
            check("400 spent leaves 600", k.leftToday() == 600, "left " + k.leftToday());
            c.set(at(2026, 12, 29, 11, 0));
            check("a clock moved backwards gives nothing back", k.leftToday() == 600, "left " + k.leftToday());
            check("the backwards move is written down", b.has("clock_backwards"));
            c.set(at(2026, 12, 29, 13, 0));
            check("coming back forward does not reset either", k.leftToday() == 600, "left " + k.leftToday());
            // A date change that is earlier than the stored day, without the clock going back in time.
            c.set(at(2026, 12, 28, 23, 0));
            check("an earlier date does not reopen the old day", k.leftToday() == 600, "left " + k.leftToday());
            check("the refused day is written down", b.has("day_refused") || b.has("clock_backwards"));
        }

        // 10. The cap, the paid switch, and a free model.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            check("paid is off by default", !k.paidEnabled());
            check("a paid request is refused while paid is off",
                    k.reserve("p1", "m", "step", 1, 25) == Credits.Result.PAID_OFF);
            k.setPaid(true);
            check("a paid request inside the cap is accepted",
                    k.reserve("p2", "m", "step", 1, 200) == Credits.Result.OK);
            check("a paid request that would pass the cap is refused",
                    k.reserve("p3", "m", "step", 1, 400) == Credits.Result.OVER_CAP);
            k.settle("p2", 1, 200, "provider");
            check("the paid spend is counted", k.paidLeftCents() == 300, "left " + k.paidLeftCents());
            check("a free model costs no credits",
                    k.reserve("f1", "free-model", "step", 0, 0) == Credits.Result.OK);
            int before = k.leftToday();
            k.settle("f1", 0, 0, "provider");
            check("a free model leaves the balance alone", k.leftToday() == before, "left " + k.leftToday());
            check("a paid request is refused at the cap even with credits left",
                    k.reserve("p4", "m", "step", 1, 301) == Credits.Result.OVER_CAP);
        }

        // 11. The allowance is a setting, and running out says so plainly.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.setAllowance(100);
            check("the allowance can be set", k.allowance() == 100 && k.leftToday() == 100, "left " + k.leftToday());
            check("a request inside the allowance runs", k.reserve("a", "m", "step", 60, 0) == Credits.Result.OK);
            check("a request that would pass it is refused",
                    k.reserve("b", "m", "step", 60, 0) == Credits.Result.NO_CREDITS);
            check("the refusal names the shortfall", k.note().contains("credits left"), k.note());
            check("nothing was reserved for the refused request", k.openCount() == 1, "open " + k.openCount());
        }

        // 12. One line for the screen, in one shape.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Credits k = new Credits(new Credits.State(), c, new Book());
            k.setAllowance(1000);
            k.setPaid(true);
            k.reserve("a", "m", "step", 10, 140);
            k.settle("a", 10, 140, "provider");
            String line = k.describe();
            check("the line says what is left today", line.contains("Credits 990 of 1000 left today"), line);
            check("the line says when it resets", line.contains("00:00 Cairo"), line);
            check("the line says what is spent against the cap", line.contains("1.40 of 5.00 dollars"), line);
        }

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
