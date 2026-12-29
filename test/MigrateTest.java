import com.freeslide.Credits;
import com.freeslide.Migrate;
import com.freeslide.Snapshot;

/**
 * The money unit changed from cents to micro-dollars, so the files written before it have to be
 * converted exactly once, and an old cent value must never be read as micro-dollars.
 */
public class MigrateTest {

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (ok) {
            System.out.println("ok " + what + ": " + detail);
        } else {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    /** A snapshot exactly as the previous version wrote it: money in cents, no version field. */
    static final String OLD = "{\"day\":\"2026-12-28\",\"spent\":120,\"reserved\":30,\"month\":\"2026-12\","
            + "\"paid\":140,\"paidReserved\":25,\"seen\":1767000000000,\"allowance\":1000,\"paidOn\":true,"
            + "\"cap\":500,\"held\":[\"r1|gemini-3.8-flash|model call|30|25|1767000000000\"],"
            + "\"pending\":[\"p1|12|7\"]}\n#end\n";

    /** One ledger line exactly as the previous version wrote it. */
    static final String OLD_LINE = "{\"tx\":\"settle-1-1\",\"kind\":\"settle\",\"at\":1767000000000,"
            + "\"day\":\"2026-12-28\",\"id\":\"r0\",\"model\":\"gemini-3.8-flash\",\"provider\":\"gemini\","
            + "\"credits\":12,\"cents\":140,\"source\":\"provider\",\"status\":\"confirmed\","
            + "\"why\":\"as reserved\",\"left\":880}";

    public static void main(String[] a) {
        // 1. The old snapshot is recognised as old, and the new one as new.
        check("an old snapshot is recognised", Migrate.snapshotIsOld(OLD), "old");
        check("a converted snapshot is not old any more",
                !Migrate.snapshotIsOld(Migrate.snapshot(OLD)), "converted");

        // 2. An old snapshot cannot be read as the current format: cents are never taken for micros.
        check("an old snapshot is refused by the reader before it is converted",
                Snapshot.parse(OLD) == null, "refused");

        // 3. The conversion multiplies by ten thousand, once.
        String now = Migrate.snapshot(OLD);
        Credits.State s = Snapshot.parse(now);
        check("the converted snapshot reads", s != null, s == null ? "null" : "read");
        check("140 cents becomes 1,400,000 micro-dollars", s != null && s.paidMicroUsd == 1_400_000L,
                s == null ? "null" : "paid " + s.paidMicroUsd);
        check("25 reserved cents becomes 250,000 micro-dollars", s != null && s.paidReservedMicroUsd == 250_000L,
                s == null ? "null" : "reserved " + s.paidReservedMicroUsd);
        check("the day survives the conversion", s != null && "2026-12-28".equals(s.dayKey), "day");
        check("the credits spent survive", s != null && s.spentToday == 120, "spent");
        check("the allowance survives", s != null && s.allowance == 1000, "allowance");
        check("paid being on survives", s != null && s.paidEnabled, "paidOn");

        // 4. The money inside the reservations survives too, and is converted with them.
        check("the open reservation survives", s != null && s.held.size() == 1, s == null ? "null" : "held " + s.held);
        check("the reservation's money is converted",
                s != null && s.held.size() == 1 && s.held.get(0).contains("|250000|"),
                s == null ? "null" : s.held.toString());
        check("the pending request survives", s != null && s.pending.size() == 1, s == null ? "null" : "pending " + s.pending);
        check("the pending request's money is converted",
                s != null && s.pending.size() == 1 && s.pending.get(0).endsWith("|70000"),
                s == null ? "null" : s.pending.toString());

        // 5. Converting twice changes nothing.
        check("a second conversion of the snapshot changes nothing",
                Migrate.snapshot(now).equals(now), "idempotent");

        // 6. The old ledger line is converted, and the value is not read as micro-dollars.
        check("an old ledger line is recognised", Migrate.ledgerIsOld(OLD_LINE), "old");
        String converted = Migrate.ledger(OLD_LINE);
        check("the old money field is gone", converted != null && !converted.contains("\"cents\""),
                converted == null ? "null" : converted);
        check("140 cents becomes 1,400,000 micro-dollars in the line",
                converted != null && converted.contains("\"microUsd\":1400000"), converted == null ? "null" : converted);
        check("the rest of the line is untouched",
                converted != null && converted.contains("\"credits\":12") && converted.contains("\"id\":\"r0\"")
                        && converted.contains("\"why\":\"as reserved\""), "kept");
        Credits.State replayed = Credits.replay(java.util.Arrays.asList(converted));
        check("the replayed spend is the converted amount", replayed.paidMicroUsd == 1_400_000L,
                "paid " + replayed.paidMicroUsd);
        check("the replayed line is not read as micro-dollars already", replayed.paidMicroUsd != 140L,
                "paid " + replayed.paidMicroUsd);

        // 7. A ledger already in the current format is left exactly as it is.
        check("a current ledger is not old", !Migrate.ledgerIsOld(converted), "new");
        check("converting a current ledger changes nothing", converted.equals(Migrate.ledger(converted)), "idempotent");

        // 8. A line with no money field is untouched, and the word "cents" in a reason is not a field.
        String noMoney = "{\"kind\":\"day_closed\",\"credits\":0,\"why\":\"closed with 140 cents spent\"}";
        check("a line with no money field is not old", !Migrate.ledgerIsOld(noMoney), "new");
        check("the word cents inside a reason is not treated as the field",
                Migrate.ledger(noMoney).equals(noMoney), Migrate.ledger(noMoney));

        // 9. A whole old ledger, line after line.
        {
            String two = OLD_LINE + "\n" + OLD_LINE.replace("\"settle-1-1\"", "\"settle-2-1\"")
                    .replace("\"cents\":140", "\"cents\":60") + "\n";
            String out = Migrate.ledger(two);
            check("both lines are converted", out != null && out.contains("1400000") && out.contains("600000"),
                    out == null ? "null" : "converted");
            check("the line count is unchanged", out != null && out.split("\n").length == 2, "two lines");
            check("the ledger replays to the sum", Credits.replay(java.util.Arrays.asList(out.split("\n")))
                    .paidMicroUsd == 2_000_000L, "paid");
        }

        // 10. An interrupted migration: one file converted, the other not.
        {
            String oldSnap = OLD;
            String newLedger = Migrate.ledger(OLD_LINE);
            check("the ledger is already converted, the snapshot is not",
                    Migrate.ledgerIsOld(newLedger) == false && Migrate.snapshotIsOld(oldSnap), "half done");
            // Finishing it converts only the snapshot, and the ledger is left alone.
            check("finishing the migration converts the snapshot once",
                    Snapshot.parse(Migrate.snapshot(oldSnap)) != null, "converted");
            check("and the already-converted ledger is not converted again",
                    Migrate.ledger(newLedger).equals(newLedger), "unchanged");
        }

        // 11. A snapshot that cannot be converted is refused, not guessed.
        check("a truncated old snapshot is not converted", Migrate.snapshot("{\"day\":\"2026-12-28\",\"paid\":14") == null,
                "refused");
        check("an old snapshot with no day is not converted", Migrate.snapshot("{\"paid\":14}\n#end\n") == null,
                "refused");

        // 12. Nothing to convert is not a conversion.
        check("an empty snapshot is not old", !Migrate.snapshotIsOld(""), "empty");
        check("an empty ledger is not old", !Migrate.ledgerIsOld(""), "empty");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
