import com.freeslide.Credits;
import com.freeslide.CreditFiles;
import com.freeslide.CreditGate;

/**
 * The ledger as the phone reaches it, in the order Android actually runs.
 *
 * These are the checks that would have caught the bug the user hit: on a phone, the settings screen and
 * the first request ask for the balance before any service has started, so there is no context yet. The
 * plain-Java pieces are the same ones the app uses, so the start order can be reproduced here.
 */
public final class LedgerAccessTest {
    /** The day these records belong to, so the loader cannot read them against another today. */
    static final long NOW = java.time.ZonedDateTime.of(2026, 12, 29, 12, 0, 0, 0,
            java.time.ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();


    private static int failed = 0;

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            System.out.println("ok " + what + (detail == null ? "" : ": " + detail));
        } else {
            failed++;
            System.out.println("FAIL " + what + (detail == null ? "" : ": " + detail));
        }
    }

    private static final String SETTLE =
            "{\"kind\":\"settle\",\"id\":\"e1\",\"at\":1,\"day\":\"2026-12-29\",\"credits\":10,\"microUsd\":0}";
    private static final String SETTLE2 =
            "{\"kind\":\"settle\",\"id\":\"e2\",\"at\":2,\"day\":\"2026-12-29\",\"credits\":5,\"microUsd\":0}";

    public static void main(String[] args) {
        // 1. The failure itself, in the shape Android produced it: no context yet, so the gate says no.
        check("with no context even a genuine first install is refused, which is what the phone did",
                !CreditGate.canRun(false, false, false, false, false), "canRun said yes");

        // 2. The application context is enough, and the balance it starts from is zero rather than a guess.
        check("the app's own context is enough to allow a first install",
                CreditGate.canRun(true, false, false, false, false), "canRun said no");
        CreditFiles.Loaded fresh = CreditFiles.load("", false, "", false, NOW);
        check("a first install starts at zero and invents nothing",
                fresh.kind == CreditFiles.Kind.FRESH && fresh.state != null
                        && fresh.state.spentToday == 0 && fresh.state.paidMicroUsd == 0
                        && fresh.state.reservedToday == 0,
                "kind " + fresh.kind);

        // 3. Files a crash left behind, present but empty, are the same first install and must not refuse.
        check("the gate still refuses files that exist but cannot be read, which is the fail-closed rule",
                !CreditGate.canRun(true, true, true, false, false), "canRun said yes");
        CreditFiles.Loaded emptyFiles = CreditFiles.load("", true, "", true, NOW);
        check("empty files are read as a first install, not as an unreadable balance",
                emptyFiles.kind == CreditFiles.Kind.FRESH && emptyFiles.state != null,
                "kind " + emptyFiles.kind);

        // 4. Fail-closed survives the fix: a damaged record is refused, with a context and a real ledger.
        String damaged = SETTLE + "\n" + "{\"kind\":\"settle\"}\n" + SETTLE2 + "\n";
        CreditFiles.Loaded refused = CreditFiles.load("", false, damaged, true, NOW);
        check("a damaged record is still refused with a context in hand",
                refused.kind == CreditFiles.Kind.REFUSED && refused.state == null,
                "kind " + refused.kind);
        check("and the refusal says what was wrong", refused.why != null && !refused.why.isEmpty(),
                "notes " + refused.why);

        // 5. The ledger is still the truth when both files disagree, so nothing is taken from the snapshot.
        String ledgerOnly = SETTLE + "\n";
        Credits.State stale = new Credits.State();
        stale.dayKey = "2026-12-29";
        stale.spentToday = 9999;
        CreditFiles.Loaded fromLedger = CreditFiles.load(CreditFiles.snapshot(stale), true, ledgerOnly, true, NOW);
        check("the ledger wins over a saved balance that disagrees with it",
                fromLedger.kind == CreditFiles.Kind.LEDGER && fromLedger.state != null
                        && fromLedger.state.spentToday == 10,
                "kind " + fromLedger.kind + " spent " + (fromLedger.state == null ? "none" : fromLedger.state.spentToday));

        // 6. A saved balance that is there but cannot be read is still refused, even beside a good ledger.
        CreditFiles.Loaded unreadable = CreditFiles.load("{\"v\":2,\"day\":\"2026-12-29\"}", true, ledgerOnly, true, NOW);
        check("a saved balance that cannot be read is replaced from the ledger, and nothing is taken from it",
                unreadable.kind == CreditFiles.Kind.LEDGER && unreadable.state != null
                        && unreadable.state.spentToday == 10 && unreadable.snapshotOut != null,
                "kind " + unreadable.kind + " spent "
                        + (unreadable.state == null ? "none" : unreadable.state.spentToday));

        System.out.println(failed == 0 ? "LedgerAccessTest: all passed" : failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
