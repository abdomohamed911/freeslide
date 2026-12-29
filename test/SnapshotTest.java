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

    static final String GOOD = "{\"day\":\"2026-12-29\",\"spent\":120,\"reserved\":0,\"month\":\"2026-12\","
            + "\"paid\":0,\"paidReserved\":0,\"seen\":1,\"allowance\":1000,\"paidOn\":false,\"cap\":500,"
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
