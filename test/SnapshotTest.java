import com.freeslide.CreditGate;
import com.freeslide.Credits;
import com.freeslide.Snapshot;

/** The snapshot is trusted only when it is complete, and a broken one never becomes a fresh balance. */
public class SnapshotTest {

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        } else {
            System.out.println("ok " + what + ": " + detail);
        }
    }

    static final String GOOD = "{\"v\":2,\"day\":\"2026-12-29\",\"spent\":120,\"reserved\":0,\"month\":\"2026-12\","
            + "\"paidMicro\":0,\"paidReservedMicro\":0,\"seen\":1,\"allowance\":1000,\"paidOn\":false,\"cap\":500,"
            + "\"held\":[],\"pending\":[]}\n#end\n";

    /** The same snapshot as the version before micro-dollars wrote it: cents, and no version field. */
    static final String OLD = "{\"day\":\"2026-12-29\",\"spent\":120,\"reserved\":0,\"month\":\"2026-12\","
            + "\"paid\":140,\"paidReserved\":0,\"seen\":1,\"allowance\":1000,\"paidOn\":false,\"cap\":500,"
            + "\"held\":[],\"pending\":[]}\n#end\n";

    public static void main(String[] a) {
        Credits.State ok = Snapshot.parse(GOOD);
        check("a complete snapshot is accepted", ok != null && ok.spentToday == 120,
                ok == null ? "null" : "spent " + ok.spentToday);

        check("an empty snapshot is refused", Snapshot.parse("") == null, "empty");
        check("a snapshot with no sentinel is refused", Snapshot.parse("{\"day\":\"2026-12-29\"}") == null, "no sentinel");
        check("a snapshot cut before its closing brace is refused",
                Snapshot.parse("{\"day\":\"2026-12-29\",\"spent\":12\n#end\n") == null, "truncated");
        check("a snapshot with no day is refused", Snapshot.parse("{\"spent\":12}\n#end\n") == null, "no day");
        check("a snapshot with a negative allowance is refused",
                Snapshot.parse("{\"day\":\"2026-12-29\",\"allowance\":-5}\n#end\n") == null, "negative");
        check("null is refused", Snapshot.parse(null) == null, "null");

        // The format changed with the money unit, so an old file is refused here and converted first.
        check("an old-format snapshot is refused, not read as micro-dollars",
                Snapshot.parse(OLD) == null, "refused");
        check("a snapshot with no version at all is refused",
                Snapshot.parse("{\"day\":\"2026-12-29\",\"spent\":1}\n#end\n") == null, "refused");

        // The reservations that were open when the app stopped are part of the balance.
        {
            String held = "{\"v\":2,\"day\":\"2026-12-29\",\"spent\":0,\"reserved\":40,\"month\":\"2026-12\","
                    + "\"paidMicro\":0,\"paidReservedMicro\":300000,\"seen\":1,\"allowance\":1000,"
                    + "\"paidOn\":true,\"cap\":500,"
                    + "\"held\":[\"r1|gemini-3.8-flash|model call|40|300000|1767000000000\"],"
                    + "\"pending\":[\"p1|12|70000\"]}\n#end\n";
            Credits.State s2 = Snapshot.parse(held);
            check("the held reservation is read back", s2 != null && s2.held.size() == 1,
                    s2 == null ? "null" : "held " + s2.held);
            check("the pending request is read back", s2 != null && s2.pending.size() == 1,
                    s2 == null ? "null" : "pending " + s2.pending);
            check("the money set aside is read back", s2 != null && s2.paidReservedMicroUsd == 300_000L,
                    s2 == null ? "null" : "reserved " + s2.paidReservedMicroUsd);
        }

        // A snapshot that says it is holding less than it holds cannot be allowed to free the
        // difference: the reservations are the evidence, so they win.
        {
            String shortfall = "{\"v\":2,\"day\":\"2026-12-29\",\"spent\":0,\"reserved\":0,\"month\":\"2026-12\","
                    + "\"paidMicro\":0,\"paidReservedMicro\":0,\"seen\":1,\"allowance\":1000,"
                    + "\"paidOn\":true,\"cap\":500,"
                    + "\"held\":[\"r9|m|model call|40|300000|1767000000000\"],\"pending\":[]}\n#end\n";
            Credits.State s3 = Snapshot.parse(shortfall);
            check("the credits it is holding are not freed", s3 != null && s3.reservedToday == 40,
                    s3 == null ? "null" : "reserved " + s3.reservedToday);
            check("the money it is holding is not freed", s3 != null && s3.paidReservedMicroUsd == 300_000L,
                    s3 == null ? "null" : "reserved " + s3.paidReservedMicroUsd);
        }

        // The gate decides what happens next, and it never starts fresh over a damaged file.
        check("a broken snapshot with no ledger refuses to run", !CreditGate.canRun(true, false, true, false, false),
                "refused");
        check("a broken snapshot with a readable ledger runs from the ledger",
                CreditGate.canRun(true, true, true, false, true), "recovered");
        check("a genuine first install runs", CreditGate.canRun(true, false, false, false, false), "first install");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
