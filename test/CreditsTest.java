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

        public boolean append(String json) {
            lines.add(json);
            return true;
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
                    k.reserve("p1", "m", "step", 1, 25 * 10_000L) == Credits.Result.PAID_OFF);
            k.setPaid(true);
            check("a paid request inside the cap is accepted",
                    k.reserve("p2", "m", "step", 1, 200 * 10_000L) == Credits.Result.OK);
            check("a paid request that would pass the cap is refused",
                    k.reserve("p3", "m", "step", 1, 400 * 10_000L) == Credits.Result.OVER_CAP);
            k.settle("p2", 1, 200 * 10_000L, "provider");
            check("the paid spend is counted", k.paidLeftCents() == 300, "left " + k.paidLeftCents());
            check("a free model costs no credits",
                    k.reserve("f1", "free-model", "step", 0, 0) == Credits.Result.OK);
            int before = k.leftToday();
            k.settle("f1", 0, 0, "provider");
            check("a free model leaves the balance alone", k.leftToday() == before, "left " + k.leftToday());
            check("a paid request is refused at the cap even with credits left",
                    k.reserve("p4", "m", "step", 1, 301 * 10_000L) == Credits.Result.OVER_CAP);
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
            k.reserve("a", "m", "step", 10, 140 * 10_000L);
            k.settle("a", 10, 140 * 10_000L, "provider");
            String line = k.describe();
            check("the line says what is left today", line.contains("Credits 990 of 1000 left today"), line);
            check("the line says when it resets", line.contains("00:00 Cairo"), line);
            check("the line says what is spent against the cap", line.contains("1.40 of 5.00 dollars"), line);
        }

        // 13. The third state: unknown usage is pending, not a refund and not a confirmed charge.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("t1", "gemini-3.5-flash-lite", "model call", 30, 0);
            check("an unknown outcome settles at the estimate",
                    k.settleUnknown("t1", "the provider did not report usage") == Credits.Result.OK);
            check("it is charged, not handed back", k.spentToday() == 30, "spent " + k.spentToday());
            check("it is marked pending", k.pendingCount() == 1, "pending " + k.pendingCount());
            check("the ledger says pending", b.has("\"status\":\"pending\""));
            check("the provider is named in the record", b.has("\"provider\":\"gemini\""));
            check("resolving it applies the provider's number",
                    k.resolve("t1", 12, 0, "provider") == Credits.Result.OK);
            check("the balance follows the resolution", k.spentToday() == 12, "spent " + k.spentToday());
            check("nothing is left pending", k.pendingCount() == 0);
            check("a second resolution is refused",
                    k.resolve("t1", 99, 0, "provider") == Credits.Result.ALREADY_SETTLED);
            check("the second resolution moves nothing", k.spentToday() == 12, "spent " + k.spentToday());
        }

        // 14. Two threads settling one request id: exactly one wins.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            final Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("race", "m", "model call", 20, 0);
            final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            final java.util.List<Credits.Result> results =
                    java.util.Collections.synchronizedList(new ArrayList<>());
            List<Thread> threads = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Thread t = new Thread(() -> {
                    try {
                        go.await();
                    } catch (InterruptedException ignored) {
                    }
                    results.add(k.settle("race", 20, 0, "provider"));
                });
                t.start();
                threads.add(t);
            }
            go.countDown();
            for (Thread t : threads) {
                try {
                    t.join(5000);
                } catch (InterruptedException ignored) {
                }
            }
            int ok = 0;
            for (Credits.Result r : results) if (r == Credits.Result.OK) ok++;
            check("two settlements racing for one id: exactly one is accepted", ok == 1, "accepted " + ok);
            check("the charge happened once", k.spentToday() == 20, "spent " + k.spentToday());
        }

        // 15. Twenty threads competing for what is left: the balance is never overdrawn.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            final Credits k = new Credits(new Credits.State(), c, b);
            k.setAllowance(100);
            final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            final java.util.concurrent.atomic.AtomicInteger accepted = new java.util.concurrent.atomic.AtomicInteger();
            List<Thread> threads = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                final int n = i;
                Thread t = new Thread(() -> {
                    try {
                        go.await();
                    } catch (InterruptedException ignored) {
                    }
                    if (k.reserve("c" + n, "m", "model call", 10, 0) == Credits.Result.OK) accepted.incrementAndGet();
                });
                t.start();
                threads.add(t);
            }
            go.countDown();
            for (Thread t : threads) {
                try {
                    t.join(5000);
                } catch (InterruptedException ignored) {
                }
            }
            check("exactly ten of twenty reservations fit in 100 credits", accepted.get() == 10,
                    "accepted " + accepted.get());
            check("the balance is not negative", k.leftToday() >= 0, "left " + k.leftToday());
            check("the held total matches the ten that were accepted", k.leftToday() == 0, "left " + k.leftToday());
            check("the ledger agrees with the balance",
                    b.count("\"kind\":\"reserve\",") == 10,
                    "accepted reserve lines " + b.count("\"kind\":\"reserve\","));
        }

        // 16. A settlement and a refund racing for the same id: one wins, nothing double counts.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            final Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("sr", "m", "model call", 25, 0);
            final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            final java.util.List<Credits.Result> results =
                    java.util.Collections.synchronizedList(new ArrayList<>());
            Thread a = new Thread(() -> {
                try {
                    go.await();
                } catch (InterruptedException ignored) {
                }
                results.add(k.settle("sr", 25, 0, "provider"));
            });
            Thread r = new Thread(() -> {
                try {
                    go.await();
                } catch (InterruptedException ignored) {
                }
                results.add(k.refund("sr", "cancelled"));
            });
            a.start();
            r.start();
            go.countDown();
            try {
                a.join(5000);
                r.join(5000);
            } catch (InterruptedException ignored) {
            }
            int ok = 0;
            for (Credits.Result x : results) if (x == Credits.Result.OK) ok++;
            check("settle against refund: exactly one is accepted", ok == 1, "accepted " + ok);
            check("the balance reflects one outcome only", k.spentToday() == 25 || k.spentToday() == 0,
                    "spent " + k.spentToday());
        }

        // 17. A shutdown mid-operation leaves a pending request, and recovery charges it once.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("shutdown", "m", "model call", 15, 0);
            // The process dies here. On the next start the same state and ledger are loaded again.
            Credits after = new Credits(k.state(), c, b);
            c.advance(11 * 60 * 1000);
            check("the interrupted request is recovered on the next start", after.recover(10 * 60 * 1000) == 1);
            check("it is charged once, at its estimate", after.spentToday() == 15, "spent " + after.spentToday());
            check("recovering again does nothing", after.recover(10 * 60 * 1000) == 0);
            check("the balance did not move twice", after.spentToday() == 15, "spent " + after.spentToday());
        }

        // 18. The ledger replays to the same balance, which is what a lost snapshot falls back to.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("a", "m", "model call", 40, 0);
            k.settle("a", 30, 0, "provider");
            k.reserve("b", "m", "model call", 20, 0);
            k.refund("b", "failed");
            k.reserve("c", "m", "model call", 10, 0);
            k.settleUnknown("c", "no usage reported");
            Credits.State replayed = Credits.replay(b.lines);
            check("the replay gets the same day", replayed.dayKey.equals(k.state().dayKey),
                    replayed.dayKey + " vs " + k.state().dayKey);
            check("the replay gets the same spend", replayed.spentToday == k.spentToday(),
                    replayed.spentToday + " vs " + k.spentToday());
            check("the replay gets the same paid spend", replayed.paidMicroUsd == k.state().paidMicroUsd);
            check("a torn ledger line is skipped, not counted", Credits.replay(java.util.Arrays.asList(
                    b.lines.get(0), "{\"kind\":\"settle\",\"credits\":")).spentToday == 0);
        }

        // 19. Settings cannot be set to nonsense, and losing them does not mint a day.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.setAllowance(-500);
            check("a negative allowance becomes zero", k.allowance() == 0, "allowance " + k.allowance());
            k.setAllowance(50_000_000);
            check("an absurd allowance is capped", k.allowance() == 100_000, "allowance " + k.allowance());
            k.setCapCents(-1);
            check("a negative cap becomes zero", k.paidLeftCents() == 0, "left " + k.paidLeftCents());
            k.setCapCents(10_000_000);
            k.setPaid(true);
            check("an absurd cap is capped too", k.paidLeftCents() == 100_000, "left " + k.paidLeftCents());
            k.setAllowance(100);
            k.reserve("x", "m", "model call", 60, 0);
            k.settle("x", 60, 0, "provider");
            // The preferences are cleared, so the allowance comes back at its default.
            k.applySettings(1000, false, 500);
            check("clearing preferences does not hand back the day's spend", k.spentToday() == 60,
                    "spent " + k.spentToday());
            check("clearing preferences does not open a new day", k.leftToday() == 940, "left " + k.leftToday());
        }

        // 20. Time: the Cairo day, across DST, across a reboot, and across a changed clock.
        {
            // Cairo leaves daylight saving on the last Thursday of October, at midnight.
            Clock c = new Clock(at(2026, 10, 29, 23, 30));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("d1", "m", "model call", 100, 0);
            k.settle("d1", 100, 0, "provider");
            c.set(at(2026, 10, 30, 0, 30));
            check("the day turns over across the DST change", k.leftToday() == 1000, "left " + k.leftToday());
            check("the closed day is written down once", b.count("day_closed") == 1);
            // A phone opened for the first time just after midnight.
            Clock late = new Clock(at(2026, 10, 31, 0, 5));
            Credits fresh = new Credits(new Credits.State(), late, new Book());
            check("a first read after midnight is that day", fresh.leftToday() == 1000, "left " + fresh.leftToday());
            check("and it is the Cairo date", fresh.state().dayKey.equals("2026-10-31"), fresh.state().dayKey);
            // A reboot, then the clock is changed backwards: no second allowance.
            fresh.reserve("d2", "m", "model call", 400, 0);
            fresh.settle("d2", 400, 0, "provider");
            late.set(at(2026, 10, 30, 20, 0));
            check("after a reboot and a backwards clock, nothing is given back", fresh.leftToday() == 600,
                    "left " + fresh.leftToday());
        }

        // 21. Recovery followed by a replay counts the request once, not twice.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("rec", "m", "model call", 70, 0);
            c.advance(11 * 60 * 1000);
            k.recover(10 * 60 * 1000);
            check("the recovery charged the estimate once", k.spentToday() == 70, "spent " + k.spentToday());
            Credits.State replayed = Credits.replay(b.lines);
            check("a replay after a recovery still charges it once", replayed.spentToday == 70,
                    "replayed " + replayed.spentToday + " from " + b.lines.size() + " lines");
            check("the ledger has both the settle and the marker",
                    b.has("\"kind\":\"settle\"") && b.has("\"kind\":\"recovered\""));
            check("a marker alone adds nothing", Credits.replay(java.util.Arrays.asList(
                    "{\"kind\":\"recovered\",\"credits\":70,\"day\":\"2026-12-29\",\"at\":1}")).spentToday == 0);
        }

        // 22. A pending request survives a restart, and can still be resolved afterwards.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.reserve("p1", "m", "model call", 25, 0);
            k.settleUnknown("p1", "no usage");
            check("it is pending in this process", k.pendingCount() == 1);
            Credits afterRestart = new Credits(k.state(), c, b);
            check("it is still pending after a restart", afterRestart.pendingCount() == 1,
                    "pending " + afterRestart.pendingCount());
            Credits.State replayed = Credits.replay(b.lines);
            check("a replay rebuilds the pending list", replayed.pending.toString().contains("p1"),
                    "pending " + replayed.pending);
            check("it can be resolved after the restart",
                    afterRestart.resolve("p1", 5, 0, "provider") == Credits.Result.OK);
            check("the resolution moved the balance once", afterRestart.spentToday() == 5,
                    "spent " + afterRestart.spentToday());
            check("and it is no longer pending", afterRestart.pendingCount() == 0);
        }

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
