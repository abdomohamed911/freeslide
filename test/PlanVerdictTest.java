import com.freeslide.Outcome;

/**
 * A run that did exactly what it said read UNCERTAIN on every line. The quick check was skipped for want of credits,
 * and a plan line fell through the outcome classifier to its last line, so "plan set" came back UNCERTAIN and the card
 * showed UNCERTAIN 1 for a clean run.
 */
public class PlanVerdictTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Outcome.classify("plan set") == Outcome.Kind.SUCCESS, "setting the plan line is a success");
        ok(Outcome.classify("noted") == Outcome.Kind.SUCCESS, "a note is a success");
        ok(Outcome.classify("plan open Clock app") == Outcome.Kind.UNCERTAIN,
                "prose that is not one of the app's own results stays unknown");
        ok(Outcome.classify("no change on screen") == Outcome.Kind.UNCERTAIN, "a press that moved nothing stays unknown");

        System.out.println("PlanVerdictTest ok: " + checks + " checks");
    }
}
