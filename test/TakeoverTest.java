import com.freeslide.Epoch;
import com.freeslide.Takeover;

/** The two rules that keep a run from fighting the person holding the phone. */
public class TakeoverTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        // Taking the phone back.
        check("a busy screen with our hands off it is a takeover",
                Takeover.detected(Takeover.EVENTS, Takeover.QUIET_MS, false), "not detected");
        check("a busy screen right after our own action is not",
                !Takeover.detected(Takeover.EVENTS, Takeover.QUIET_MS - 1, false), "detected");
        check("a quiet screen is never a takeover",
                !Takeover.detected(Takeover.EVENTS - 1, 60_000, false), "detected");
        check("an already paused run is not paused again",
                !Takeover.detected(1000, 60_000, true), "detected");
        check("the line says what happened and what to do",
                Takeover.line().contains("paused") && Takeover.line().contains("Resume"), Takeover.line());

        // A new instruction replaces the plan.
        Epoch.resetForTest();
        long plan = Epoch.now();
        check("the plan in hand is current", !Epoch.stale(plan), "stale");
        long next = Epoch.bump();
        check("a new instruction makes the old plan stale", Epoch.stale(plan), "not stale");
        check("the new plan is current", !Epoch.stale(next), "stale");
        check("bumping moves the count forward", next > plan, plan + " then " + next);
        check("an epoch of zero is stale", Epoch.stale(0), "not stale");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
