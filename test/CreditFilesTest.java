import com.freeslide.CreditFiles;
import com.freeslide.Credits;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The real load and the real recovery, not the helpers around them.
 *
 * Every case here goes through CreditFiles.load(), which is the code CreditStore calls on the phone.
 * The question behind all of them is the same: after a restart, does the balance come back exactly as
 * it was, and does a request that was in flight get settled exactly once?
 */
public class CreditFilesTest {
    /** The day these records belong to, so the loader cannot read them against a different today. */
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

    static void check(String what, boolean ok) {
        check(what, ok, ok ? "yes" : "no");
    }

    static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();
    }

    public static void main(String[] a) {
        // 1. A reserve, a restart, a recovery and a settlement: the money moves once.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r1", "gemini-3.8-flash", "model call", 40, 300_000L);
            check("the reservation is held before the restart", k.openCount() == 1, "open " + k.openCount());

            String snap = CreditFiles.snapshot(k.state());
            String led = b.text();
            CreditFiles.Loaded r = CreditFiles.load(snap, true, led, true, NOW);
            check("the ledger is the one used", r.kind == CreditFiles.Kind.LEDGER, "kind " + r.kind);
            check("the held reservation came back", r.state != null && r.state.held.size() == 1,
                    r.state == null ? "null" : "held " + r.state.held);
            check("the credits it set aside came back", r.state != null && r.state.reservedToday == 40,
                    r.state == null ? "null" : "reserved " + r.state.reservedToday);
            check("the money it set aside came back", r.state != null && r.state.paidReservedMicroUsd == 300_000L,
                    r.state == null ? "null" : "reserved " + r.state.paidReservedMicroUsd);

            Credits after = new Credits(r.state, c, b);
            check("the restarted ledger has the reservation open", after.openCount() == 1, "open " + after.openCount());
            c.advance(11 * 60 * 1000);
            check("the unfinished request is recovered once", after.recover(10 * 60 * 1000) == 1, "recovered");
            check("it is charged at its estimate", after.spentToday() == 40, "spent " + after.spentToday());
            check("recovering again does nothing", after.recover(10 * 60 * 1000) == 0, "no second recovery");
            check("the balance did not move twice", after.spentToday() == 40, "spent " + after.spentToday());

            // A duplicate settlement attempt after the recovery: the provider's number arrives twice.
            after.settle("r1", 40, 300_000L, "provider");
            check("a duplicate settlement does not charge again", after.spentToday() == 40,
                    "spent " + after.spentToday());
            check("and it does not pay twice either", after.state().paidMicroUsd == 300_000L,
                    "paid " + after.state().paidMicroUsd);
            after.settle("r1", 40, 300_000L, "provider");
            check("a third attempt still does not move it", after.spentToday() == 40, "spent " + after.spentToday());
        }

        // 2. A late provider number corrects a recovered request once, and only once.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r2", "m", "model call", 50, 400_000L);
            c.advance(11 * 60 * 1000);
            k.recover(10 * 60 * 1000);
            check("it was recovered at the estimate", k.spentToday() == 50, "spent " + k.spentToday());
            k.settle("r2", 20, 150_000L, "provider");
            check("the late number corrects the charge once", k.spentToday() == 20, "spent " + k.spentToday());
            check("the money is corrected once", k.state().paidMicroUsd == 150_000L,
                    "paid " + k.state().paidMicroUsd);
            k.settle("r2", 20, 150_000L, "provider");
            check("a second late number changes nothing", k.spentToday() == 20, "spent " + k.spentToday());
        }

        // 3. A restart after the recovery: the pending request is still there and still correctable.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.reserve("r3", "m", "model call", 30, 0);
            c.advance(11 * 60 * 1000);
            k.recover(10 * 60 * 1000);
            CreditFiles.Loaded r = CreditFiles.load(CreditFiles.snapshot(k.state()), true, b.text(), true, NOW);
            Credits after = new Credits(r.state, c, b);
            check("the pending request survives the second restart", after.pendingCount() == 1,
                    "pending " + after.pendingCount());
            check("its charge survives the second restart", after.spentToday() == 30, "spent " + after.spentToday());
            check("and it can still be resolved", after.resolve("r3", 10, 0L, "provider") == Credits.Result.OK);
            check("the resolution applies the difference once", after.spentToday() == 10, "spent " + after.spentToday());
        }

        // 4. A ledger line cut off mid-write that may be a charge is kept, never dropped to zero.
        {
            String reserve = "{\"kind\":\"reserve\",\"id\":\"t1\",\"model\":\"m\",\"credits\":35,\"microUsd\":0,"
                    + "\"at\":" + at(2026, 12, 29, 12, 0) + ",\"day\":\"2026-12-29\"}";
            String torn = "{\"kind\":\"reserve\",\"id\":\"t1\",\"model\":\"m\",\"credits\":35,\"microUsd\":0";
            CreditFiles.Loaded r = CreditFiles.load("", false, reserve + "\n" + torn + "\n", true, NOW);
            check("the ledger is used", r.kind == CreditFiles.Kind.LEDGER, "kind " + r.kind);
            check("the torn reservation is kept", r.state != null && r.state.held.size() == 1,
                    r.state == null ? "null" : "held " + r.state.held);
            check("it is not dropped to zero", r.state != null && r.state.reservedToday == 35,
                    r.state == null ? "null" : "reserved " + r.state.reservedToday);
            check("the journal says what happened", r.why.contains("cut off"), r.why);
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            c.advance(11 * 60 * 1000);
            Credits k = new Credits(r.state, c, new Book());
            check("it is recovered at its estimate", k.recover(10 * 60 * 1000) == 1);
            check("the estimate is charged, not zero", k.spentToday() == 35, "spent " + k.spentToday());
        }

        // 5. A torn final settlement keeps its charge.
        {
            String settle = "{\"kind\":\"settle\",\"id\":\"s1\",\"credits\":18,\"microUsd\":90000,\"at\":"
                    + at(2026, 12, 29, 12, 0) + ",\"day\":\"2026-12-29\"}";
            String torn = "{\"kind\":\"settle\",\"id\":\"s2\",\"credits\":7,\"microUsd\":3500";
            CreditFiles.Loaded r = CreditFiles.load("", false, settle + "\n" + torn + "\n", true, NOW);
            check("a settlement with an amount cut off charges nothing", r.state != null && r.state.spentToday == 18,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("and holds the month instead", r.state != null && r.state.holdMonth,
                    r.state == null ? "null" : "holdMonth " + r.state.holdMonth);
            check("and creates no pending charge", r.state != null && r.state.pending.isEmpty(),
                    r.state == null ? "null" : "pending " + r.state.pending);

            // The same fragment, but for a request the readable part already settled: not counted again.
            String repeat = "{\"kind\":\"settle\",\"id\":\"s1\",\"credits\":18,\"microUsd\":9000";
            CreditFiles.Loaded again = CreditFiles.load("", false, settle + "\n" + repeat + "\n", true, NOW);
            check("a fragment that repeats a settled request is not counted twice",
                    again.state != null && again.state.spentToday == 18,
                    again.state == null ? "null" : "spent " + again.state.spentToday);
            check("and it says why", again.why.contains("not counted again"), again.why);
        }

        // 6. A malformed line that is not the last one refuses everything.
        {
            String good = "{\"kind\":\"settle\",\"id\":\"x\",\"credits\":10,\"microUsd\":0,\"day\":\"2026-12-29\",\"at\":1}";
            CreditFiles.Loaded r = CreditFiles.load("", false, good + "\nthis is not a record\n" + good + "\n", true, NOW);
            check("an invalid line in the middle refuses the load", r.kind == CreditFiles.Kind.REFUSED,
                    "kind " + r.kind);
            check("the refusal says why", r.why.contains("not a valid record"), r.why);
            check("and there is no balance to run on", r.state == null, "no state");
        }

        // 7. A snapshot that cannot be read, with a readable ledger, comes from the ledger.
        {
            Book b = new Book();
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, false, 500);
            k.reserve("l1", "m", "model call", 70, 0);
            k.settle("l1", 70, 0, "provider");
            CreditFiles.Loaded r = CreditFiles.load("{\"day\":\"2026-12-29\",\"spent\":12\n#end\n", true, b.text(), true);
            check("the ledger is used", r.kind == CreditFiles.Kind.LEDGER, "kind " + r.kind);
            check("the spend comes back", r.state != null && r.state.spentToday == 70,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
        }

        // 8. No files at all is a first install, and it starts clean.
        {
            CreditFiles.Loaded r = CreditFiles.load("", false, "", false, NOW);
            check("a first install is fresh", r.kind == CreditFiles.Kind.FRESH, "kind " + r.kind);
            check("and has no spend", r.state != null && r.state.spentToday == 0, "spent");
            check("and nothing held", r.state != null && r.state.held.isEmpty(), "held");
        }

        // 9. A snapshot that exists and cannot be read, with no ledger, refuses.
        {
            CreditFiles.Loaded r = CreditFiles.load("{\"day\":", true, "", false);
            check("an unreadable snapshot with no ledger refuses", r.kind == CreditFiles.Kind.REFUSED,
                    "kind " + r.kind);
        }

        // 10. An old-format pair is converted and used, and the conversion is handed back to be written.
        {
            String oldSnap = "{\"day\":\"2026-12-29\",\"spent\":40,\"reserved\":0,\"month\":\"2026-12\","
                    + "\"paid\":140,\"paidReserved\":0,\"seen\":1,\"allowance\":1000,\"paidOn\":true,\"cap\":500,"
                    + "\"held\":[],\"pending\":[]}\n#end\n";
            String oldLed = "{\"kind\":\"settle\",\"id\":\"o1\",\"credits\":40,\"cents\":140,\"day\":\"2026-12-29\",\"at\":1}\n";
            CreditFiles.Loaded r = CreditFiles.load(oldSnap, true, oldLed, true, NOW);
            check("the old snapshot is converted", r.snapshotOut != null, "converted");
            check("the old ledger is converted", r.ledgerOut != null, "converted");
            check("the converted snapshot is not the old text", r.snapshotOut != null && !r.snapshotOut.equals(oldSnap), "new");
            check("the balance comes back in micro-dollars",
                    r.state != null && r.state.paidMicroUsd == 1_400_000L,
                    r.state == null ? "null" : "paid " + r.state.paidMicroUsd);
            check("the old cents were not taken for micro-dollars",
                    r.state != null && r.state.paidMicroUsd != 140L, "paid " + (r.state == null ? "null" : r.state.paidMicroUsd));
            check("the journal says it converted", r.why.contains("micro-dollars"), r.why);
            check("the converted snapshot reads back", com.freeslide.Snapshot.parse(r.snapshotOut) != null, "reads");
            check("the converted ledger replays to the same balance",
                    Credits.replay(java.util.Arrays.asList(r.ledgerOut.trim().split("\n"))).paidMicroUsd == 1_400_000L,
                    "paid");
        }

        // 11. A file already converted is not converted again on the next start.
        {
            String oldSnap = "{\"day\":\"2026-12-29\",\"spent\":0,\"reserved\":0,\"month\":\"2026-12\","
                    + "\"paid\":100,\"paidReserved\":0,\"seen\":1,\"allowance\":1000,\"paidOn\":true,\"cap\":500,"
                    + "\"held\":[],\"pending\":[]}\n#end\n";
            CreditFiles.Loaded once = CreditFiles.load(oldSnap, true, "", false, NOW);
            CreditFiles.Loaded twice = CreditFiles.load(once.snapshotOut, true, "", false, NOW);
            check("the second load writes nothing back", twice.snapshotOut == null, "no write");
            check("and the money did not grow", twice.state != null && twice.state.paidMicroUsd == 1_000_000L,
                    twice.state == null ? "null" : "paid " + twice.state.paidMicroUsd);
        }

        // 12. A snapshot whose money is already in micro-dollars is not multiplied again.
        {
            Clock c = new Clock(at(2026, 12, 29, 12, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            k.setPaid(true);
            k.reserve("m1", "m", "model call", 10, 123_456L);
            k.settle("m1", 10, 123_456L, "provider");
            CreditFiles.Loaded r = CreditFiles.load(CreditFiles.snapshot(k.state()), true, "", false, NOW);
            check("a current snapshot is not converted", r.snapshotOut == null, "no write");
            check("and the amount is unchanged", r.state != null && r.state.paidMicroUsd == 123_456L,
                    r.state == null ? "null" : "paid " + r.state.paidMicroUsd);
        }

        // 13. An old ledger that cannot be converted refuses rather than running on a guess.
        {
            String broken = "{\"kind\":\"settle\",\"id\":\"b1\",\"credits\":40,\"cents\":,\"day\":\"2026-12-29\"}\n";
            CreditFiles.Loaded r = CreditFiles.load("", false, broken, true, NOW);
            check("an unconvertible ledger refuses", r.kind == CreditFiles.Kind.REFUSED, "kind " + r.kind);
        }

        // 14. A file that exists but holds nothing is not a balance, and must not refuse the app.
        // This is the shape a crash or an interrupted first write leaves on a phone, and treating it as
        // present is what made a fresh install report the ledger as unreadable.
        {
            String settle = "{\"kind\":\"settle\",\"id\":\"e1\",\"at\":1,\"day\":\"2026-12-29\","
                    + "\"credits\":10,\"microUsd\":0}";
            CreditFiles.Loaded emptySnapshot = CreditFiles.load("", true, "", false, NOW);
            check("an empty saved balance with no ledger is a first install",
                    emptySnapshot.kind == CreditFiles.Kind.FRESH, "kind " + emptySnapshot.kind);
            CreditFiles.Loaded both = CreditFiles.load("", true, "", true, NOW);
            check("two empty files are a first install too", both.kind == CreditFiles.Kind.FRESH,
                    "kind " + both.kind);
            CreditFiles.Loaded withLedger = CreditFiles.load("", true, settle + "\n", true, NOW);
            check("an empty saved balance next to a real ledger uses the ledger",
                    withLedger.kind == CreditFiles.Kind.LEDGER
                            && withLedger.state != null && withLedger.state.spentToday == 10,
                    "kind " + withLedger.kind);
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
