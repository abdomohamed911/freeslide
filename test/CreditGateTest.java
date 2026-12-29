import com.freeslide.CreditGate;

/** Fail closed, except on a genuine first install. */
public class CreditGateTest {

    static int failed = 0;

    static void check(String what, boolean want, boolean hasContext, boolean ledger, boolean snapshot,
                      boolean snapshotRead, boolean ledgerRead) {
        boolean got = CreditGate.canRun(hasContext, ledger, snapshot, snapshotRead, ledgerRead);
        if (got != want) {
            System.out.println("FAIL " + what + ": wanted " + want + ", got " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        check("a genuine first install runs", true, true, false, false, false, false);
        check("no context means no request", false, false, false, false, false, false);
        check("no context is refused even when the files are readable", false, false, true, true, true, true);
        check("a readable snapshot runs", true, true, true, true, true, false);
        check("a readable ledger runs when the snapshot is gone", true, true, true, false, false, true);
        check("a torn snapshot with a readable ledger runs", true, true, true, true, false, true);
        check("a corrupt snapshot with no ledger refuses", false, true, true, true, false, false);
        check("an unreadable snapshot and an unreadable ledger refuse", false, true, true, true, false, false);
        check("an empty snapshot file with no ledger refuses", false, true, false, true, false, false);

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
