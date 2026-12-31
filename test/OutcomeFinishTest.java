import com.freeslide.Outcome;

/**
 * A run that finished cleanly was reported DONE and UNCERTAIN at the same time: the step log read
 * "done 7 minute timer running -> UNCERTAIN: DONE" and every action line carried COMPLETED UNCERTAIN. "done" is the
 * model's own ending, not a screen action with a result to read, and it fell through to UNCERTAIN.
 */
public class OutcomeFinishTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Outcome.classify("DONE") == Outcome.Kind.SUCCESS, "done is a success, not an unknown");
        ok(Outcome.classify("done") == Outcome.Kind.SUCCESS, "and the lower case too");
        ok(Outcome.classify("FAIL") == Outcome.Kind.FAILED, "fail is a failure");
        ok(Outcome.classify("pressed 11") == Outcome.Kind.SUCCESS, "a press is still a success");
        ok(Outcome.classify("no change on screen") == Outcome.Kind.UNCERTAIN, "a press that moved nothing is still unknown");
        ok(Outcome.classify("7 minute timer running") == Outcome.Kind.UNCERTAIN,
                "prose with no verdict stays unknown rather than being called a success");

        System.out.println("OutcomeFinishTest ok: " + checks + " checks");
    }
}
