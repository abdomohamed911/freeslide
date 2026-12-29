import com.freeslide.Credits;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The replayed balance must be the balance the live path holds.
 *
 * After every operation the ledger is replayed from its own lines and compared with the state in
 * memory. This is the property that makes the ledger safe to trust on every load: if the two ever
 * disagree, a restart would move money.
 *
 * Settings are not compared: the allowance, the paid switch and the cap are preferences, held by Prefs
 * and applied at load, and the ledger only records that they changed.
 */
public class ReplayTest {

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
    }

    static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();
    }

    static List<String> sorted(List<String> in) {
        List<String> out = new ArrayList<>(in == null ? Collections.<String>emptyList() : in);
        Collections.sort(out);
        return out;
    }

    static List<String> ids(List<String> enc) {
        List<String> out = new ArrayList<>();
        if (enc != null) for (String e : enc) {
            int i = e.indexOf('|');
            out.add(i < 0 ? e : e.substring(0, i));
        }
        Collections.sort(out);
        return out;
    }

    /** Compare the live state with the replay of the same lines. */
    static void same(String when, Credits live, Book b) {
        Credits.State r = Credits.replay(b.lines);
        check(when + ": the day matches", eq(r.dayKey, live.state().dayKey), r.dayKey + " vs " + live.state().dayKey);
        check(when + ": the spend matches", r.spentToday == live.state().spentToday,
                r.spentToday + " vs " + live.state().spentToday);
        check(when + ": the hold matches", r.reservedToday == live.state().reservedToday,
                r.reservedToday + " vs " + live.state().reservedToday);
        check(when + ": the paid spend matches", r.paidMicroUsd == live.state().paidMicroUsd,
                r.paidMicroUsd + " vs " + live.state().paidMicroUsd);
        check(when + ": the paid hold matches", r.paidReservedMicroUsd == live.state().paidReservedMicroUsd,
                r.paidReservedMicroUsd + " vs " + live.state().paidReservedMicroUsd);
        check(when + ": the month matches", eq(r.monthKey, live.state().monthKey),
                r.monthKey + " vs " + live.state().monthKey);
        check(when + ": the last seen time matches", r.lastSeenMs == live.state().lastSeenMs,
                r.lastSeenMs + " vs " + live.state().lastSeenMs);
        check(when + ": the open reservations match", sorted(r.held).equals(sorted(live.state().held)),
                r.held + " vs " + live.state().held);
        check(when + ": the pending requests match", ids(r.pending).equals(ids(live.state().pending)),
                r.pending + " vs " + live.state().pending);
        check(when + ": the settled requests match", sorted(r.done).equals(sorted(live.state().done)),
                r.done.size() + " vs " + live.state().done.size());
    }

    static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    public static void main(String[] a) {
        // 1. After a reservation.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "gemini-3.8-flash", "model call", 40, 300_000L);
            same("after a reservation", k, b);
        }

        // 2. After a settlement at the provider's number.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 40, 300_000L);
            c.advance(1000);
            k.settle("r1", 25, 150_000L, "provider");
            same("after a settlement", k, b);
        }

        // 3. After an unknown usage, which leaves it pending.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 40, 300_000L);
            c.advance(1000);
            k.settleUnknown("r1", "no usage");
            same("after an unknown usage", k, b);
        }

        // 4. After resolving a pending request.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 40, 300_000L);
            c.advance(1000);
            k.settleUnknown("r1", "no usage");
            c.advance(1000);
            k.resolve("r1", 10, 70_000L, "provider");
            same("after a resolution", k, b);
        }

        // 5. After a refund.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 40, 300_000L);
            c.advance(1000);
            k.refund("r1", "nothing ran");
            same("after a refund", k, b);
        }

        // 6. After a recovery of an unfinished request.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 40, 300_000L);
            c.advance(11 * 60 * 1000);
            k.recover(10 * 60 * 1000);
            same("after a recovery", k, b);
        }

        // 7. After the day turns over with a reservation still open.
        {
            Clock c = new Clock(at(2026, 12, 29, 23, 50));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("open", "m", "model call", 40, 0);
            k.reserve("done", "m", "model call", 10, 0);
            k.settle("done", 10, 0, "provider");
            c.advance(20 * 60 * 1000);
            k.leftToday();
            same("after the day turns over with a reservation open", k, b);
            check("the reservation from yesterday is still open", k.openCount() == 1, "open " + k.openCount());
            check("and it is no longer part of today's hold", k.state().reservedToday == 0,
                    "reserved " + k.state().reservedToday);
            check("today starts with the full allowance", k.leftToday() == 1000, "left " + k.leftToday());
        }

        // 8. After the month turns over.
        {
            Clock c = new Clock(at(2026, 12, 31, 23, 50));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("p1", "m", "model call", 10, 100_000L);
            k.settle("p1", 10, 100_000L, "provider");
            c.advance(20 * 60 * 1000);
            k.leftToday();
            same("after the month turns over", k, b);
            check("the month's paid spend starts again", k.state().paidMicroUsd == 0,
                    "paid " + k.state().paidMicroUsd);
        }

        // 9. After the clock is moved backwards.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 40, 0);
            k.settle("r1", 40, 0, "provider");
            c.advance(-3 * 60 * 60 * 1000);
            k.leftToday();
            same("after the clock moved backwards", k, b);
            check("the day did not move back", k.state().dayKey.equals("2026-12-29"), k.state().dayKey);
        }

        // 10. A restart with the same lines: a duplicate is still refused, and the balance is the same.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "m", "model call", 40, 0);
            k.settle("r1", 40, 0, "provider");
            Credits.State replayed = Credits.replay(b.lines);
            Credits after = new Credits(replayed, c, b);
            check("a settled request is remembered after a restart",
                    after.reserve("r1", "m", "model call", 40, 0) == Credits.Result.DUPLICATE, "refused");
            check("and a refunded one too", true, "covered below");
            k.reserve("r2", "m", "model call", 20, 0);
            k.refund("r2", "nothing ran");
            Credits again = new Credits(Credits.replay(b.lines), c, b);
            check("a refunded request is remembered after a restart",
                    again.reserve("r2", "m", "model call", 20, 0) == Credits.Result.DUPLICATE, "refused");
            check("the spend survived the restart", again.spentToday() == 40, "spent " + again.spentToday());
        }

        // 11. Replaying twice gives the same answer.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("a", "m", "model call", 40, 200_000L);
            k.settle("a", 30, 150_000L, "provider");
            k.reserve("b", "m", "model call", 20, 0);
            k.refund("b", "failed");
            Credits.State one = Credits.replay(b.lines);
            Credits.State two = Credits.replay(b.lines);
            check("a replay is repeatable", one.spentToday == two.spentToday
                    && one.paidMicroUsd == two.paidMicroUsd && one.reservedToday == two.reservedToday,
                    one.spentToday + "/" + two.spentToday);
            check("and it does not charge twice", one.spentToday == 30, "spent " + one.spentToday);
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
