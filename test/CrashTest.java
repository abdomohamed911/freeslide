import com.freeslide.CreditFiles;
import com.freeslide.Credits;
import com.freeslide.Durable;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The crash cases: a torn record, a crash between the ledger and the snapshot, and a truncation at
 * every single byte.
 *
 * The invariant behind all of them: a request that may have cost something never costs nothing, a
 * request that cost nothing is never charged, and a record nobody can read never quietly disappears.
 */
public class CrashTest {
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

    static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();
    }

    static final String SETTLE = "{\"kind\":\"settle\",\"id\":\"base\",\"at\":" + at(2026, 12, 29, 11, 0)
            + ",\"day\":\"2026-12-29\",\"model\":\"m\",\"provider\":\"\",\"credits\":10,\"microUsd\":0,"
            + "\"source\":\"provider\",\"status\":\"confirmed\",\"why\":\"as reserved\"}";

    static final String RESERVE = "{\"kind\":\"reserve\",\"id\":\"r1\",\"at\":" + at(2026, 12, 29, 12, 0)
            + ",\"day\":\"2026-12-29\",\"model\":\"m\",\"provider\":\"\",\"credits\":40,\"microUsd\":0,"
            + "\"source\":\"estimate\",\"why\":\"model call\"}";

    static final String NEW = "{\"kind\":\"settle\",\"id\":\"new\",\"at\":" + at(2026, 12, 29, 12, 5)
            + ",\"day\":\"2026-12-29\",\"model\":\"m\",\"provider\":\"\",\"credits\":5,\"microUsd\":0,"
            + "\"source\":\"provider\",\"status\":\"confirmed\",\"why\":\"as reserved\"}";

    public static void main(String[] a) {
        // 1. A torn record, then an append, then a reload.
        {
            String torn = "{\"kind\":\"reserve\",\"id\":\"r1\",\"at\":" + at(2026, 12, 29, 12, 0)
                    + ",\"day\":\"2026-12-29\",\"model\":\"m\",\"credits\":40,\"microUsd\":0";
            String ledger = SETTLE + "\n" + torn + "\n";
            CreditFiles.Append plan = CreditFiles.beforeAppend(ledger, NEW, at(2026, 12, 29, 12, 6));
            check("an append after a torn record rewrites the ledger", plan.text != null, "rewritten");
            check("the append is not refused", !plan.refuse, plan.note);
            check("the new record is in the rewritten ledger", plan.text != null && plan.text.contains("\"id\":\"new\""), "kept");
            check("the torn record becomes a hold, not a charge",
                    plan.text != null && plan.text.contains("\"kind\":\"hold\""), "held");
            check("nothing is left half written",
                    plan.text != null && plan.text.endsWith("\n") && !plan.text.contains("\"microUsd\":0\n{\"kind\":\"settle\",\"id\":\"new\""),
                    "clean");
            CreditFiles.Loaded back = CreditFiles.load("", false, plan.text, true, NOW);
            check("the repaired ledger loads", back.kind == CreditFiles.Kind.LEDGER, "kind " + back.kind);
            check("the old charge is still there", back.state != null && back.state.spentToday == 15,
                    back.state == null ? "null" : "spent " + back.state.spentToday);
            check("the record that was cut off holds the month and charges nothing",
                    back.state != null && back.state.holdMonth && back.state.held.isEmpty(),
                    back.state == null ? "null" : "holdMonth " + back.state.holdMonth + " held " + back.state.held);
            CreditFiles.Loaded again = CreditFiles.load("", false, plan.text, true, NOW);
            check("loading the repaired ledger twice does not double it",
                    again.state != null && again.state.spentToday == 15,
                    again.state == null ? "null" : "spent " + again.state.spentToday);
        }

        // 2. A crash between the ledger record and the snapshot save.
        {
            String ledger = SETTLE + "\n" + NEW + "\n";
            // The snapshot was written before the second charge, so it is behind by 5 credits.
            String stale = "{\"v\":2,\"day\":\"2026-12-29\",\"spent\":10,\"reserved\":0,\"month\":\"2026-12\","
                    + "\"paidMicro\":0,\"paidReservedMicro\":0,\"seen\":" + at(2026, 12, 29, 11, 0)
                    + ",\"allowance\":1000,\"paidOn\":true,\"cap\":500,\"held\":[],\"pending\":[],\"done\":[]}\n#end\n";
            CreditFiles.Loaded r = CreditFiles.load(stale, true, ledger, true, NOW);
            check("the ledger wins over the older snapshot", r.kind == CreditFiles.Kind.LEDGER, "kind " + r.kind);
            check("the charge the snapshot never saw is counted", r.state != null && r.state.spentToday == 15,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("the snapshot is caught up", r.snapshotOut != null, "rewritten");
            check("and the journal says why", r.why.contains("behind the ledger"), r.why);
            CreditFiles.Loaded after = CreditFiles.load(r.snapshotOut, true, ledger, true, NOW);
            check("a second load agrees with the first", after.state != null && after.state.spentToday == 15,
                    after.state == null ? "null" : "spent " + after.state.spentToday);
            check("and needs no further rewrite", after.snapshotOut == null, "settled");
        }

        // 3. A reservation truncated at every byte position.
        {
            int refused = 0;
            int lost = 0;
            int negative = 0;
            for (int i = 0; i < RESERVE.length(); i++) {
                String frag = RESERVE.substring(0, i);
                CreditFiles.Loaded r = CreditFiles.load("", false, SETTLE + "\n" + frag + "\n", true, NOW);
                if (r.kind == CreditFiles.Kind.REFUSED) {
                    refused++;
                    continue;
                }
                if (r.state == null) {
                    lost++;
                    continue;
                }
                if (r.state.spentToday < 0 || r.state.reservedToday < 0 || r.state.paidMicroUsd < 0
                        || r.state.paidReservedMicroUsd < 0) {
                    negative++;
                }
            }
            check("a reservation truncated anywhere never refuses the whole ledger", refused == 0, "refused " + refused);
            check("and never leaves no balance at all", lost == 0, "lost " + lost);
            check("and never makes a balance negative", negative == 0, "negative " + negative);

            // The id is readable from the point where the id is complete: it must still be accounted for.
            int missing = 0;
            int checked = 0;
            for (int i = RESERVE.indexOf("\"id\":\"r1\"") + 9; i < RESERVE.length(); i++) {
                String frag = RESERVE.substring(0, i);
                CreditFiles.Loaded r = CreditFiles.load("", false, SETTLE + "\n" + frag + "\n", true, NOW);
                if (r.state == null) continue;
                checked++;
                boolean kept = false;
                for (String h : r.state.held) if (h.startsWith("r1|")) kept = true;
                for (String p : r.state.pending) if (p.startsWith("r1|")) kept = true;
                // A partial record is accounted for either by the request it names or by a hold that
                // blocks the work it might have cost.
                if (!kept && !r.state.holdDay && !r.state.holdMonth) missing++;
            }
            check("a reservation cut off after its id is still accounted for", missing == 0,
                    "missing in " + missing + " of " + checked);
        }

        // 4. A settlement truncated at every byte position.
        {
            int refused = 0;
            int negative = 0;
            for (int i = 0; i < NEW.length(); i++) {
                String frag = NEW.substring(0, i);
                CreditFiles.Loaded r = CreditFiles.load("", false, SETTLE + "\n" + frag + "\n", true, NOW);
                if (r.kind == CreditFiles.Kind.REFUSED) refused++;
                if (r.state != null && (r.state.spentToday < 0 || r.state.paidMicroUsd < 0)) negative++;
            }
            check("a settlement truncated anywhere never refuses the whole ledger", refused == 0, "refused " + refused);
            check("and never makes a balance negative", negative == 0, "negative " + negative);
        }

        // 5. A reservation whose amount was cut off holds what is left rather than charging nothing.
        {
            String frag = "{\"kind\":\"reserve\",\"id\":\"r9\",\"at\":" + at(2026, 12, 29, 12, 0)
                    + ",\"day\":\"2026-12-29\",\"model\":\"m\",\"credits\":";
            CreditFiles.Loaded r = CreditFiles.load("", false, SETTLE + "\n" + frag + "\n", true, NOW);
            check("the amount that was cut off is not read as zero", r.state != null && r.state.holdDay,
                    r.state == null ? "null" : "holdDay " + r.state.holdDay);
            check("it is not turned into a reservation", r.state != null && r.state.held.isEmpty(),
                    r.state == null ? "null" : "held " + r.state.held);
            check("nothing was charged for it", r.state != null && r.state.spentToday == 10,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("the journal says the amount was cut off", r.why.contains("cut off"), r.why);
        }

        // 6. Repeated replay and repeated recovery count once.
        {
            String ledger = SETTLE + "\n" + RESERVE + "\n";
            Credits.State one = CreditFiles.replay(ledger);
            Credits.State two = CreditFiles.replay(ledger);
            check("a replay is repeatable", one.spentToday == two.spentToday && one.held.size() == two.held.size(),
                    one.spentToday + "/" + two.spentToday);
            long now = at(2026, 12, 29, 13, 0);
            final long[] clock = {now};
            Credits k = new Credits(one, () -> clock[0], json -> true);
            check("the reservation is recovered once", k.recover(10 * 60 * 1000) == 1, "recovered");
            check("recovering again does nothing", k.recover(10 * 60 * 1000) == 0, "no second recovery");
            check("and the charge is the estimate, once", k.spentToday() == 50, "spent " + k.spentToday());
        }

        // 7. A ledger whose final record is garbage is repaired without inventing a charge.
        {
            String garbage = "{\"kind\":\"refund\",\"id\":\"z\",\"at\":1,\"day\":\"2026-12-29\",\"credits\":10,\"microUsd\":0,\"why\":\"noth";
            CreditFiles.Loaded r = CreditFiles.load("", false, SETTLE + "\n" + garbage + "\n", true, NOW);
            check("a cut-off refund charges nothing", r.state != null && r.state.spentToday == 10,
                    r.state == null ? "null" : "spent " + r.state.spentToday);
            check("and it is not counted as a reservation", r.state != null && r.state.held.isEmpty(),
                    r.state == null ? "null" : "held " + r.state.held);
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
