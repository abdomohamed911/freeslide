import com.freeslide.Outcome;

public class OutcomeTest {
    static int failed = 0;

    static void is(String what, Outcome.Kind want, String result) {
        Outcome.Kind got = Outcome.classify(result);
        if (got != want) {
            System.out.println("FAIL " + what + ": wanted " + want + ", got " + got + " for \"" + result + "\"");
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        is("a press that moved the screen", Outcome.Kind.SUCCESS, "pressed 5 (screen changed)");
        is("a typed field", Outcome.Kind.SUCCESS, "typed 12 chars into #3");
        is("an opened app", Outcome.Kind.SUCCESS, "opened com.whatsapp");
        is("a read", Outcome.Kind.SUCCESS, "screen read");
        is("a press that changed nothing", Outcome.Kind.UNCERTAIN, "pressed 5 (no change: retry 1 of 2 for press)");
        is("a gesture that did not go through", Outcome.Kind.UNCERTAIN, "tap did not go through");
        is("nothing readable", Outcome.Kind.UNCERTAIN, "(nothing readable: this app may block screen access)");
        is("a refusal", Outcome.Kind.FAILED, "hard:element #3 is a password field");
        is("the app's own denial", Outcome.Kind.FAILED, "denied:moving money from the phone is refused");
        is("screen control off", Outcome.Kind.FAILED, "error: screen control is off");
        is("an ask that was not answered", Outcome.Kind.CANCELLED, "confirm:sending something (Send). Allow it for this session?");
        is("a stop", Outcome.Kind.CANCELLED, "stopped the run");
        is("a tab that was already selected", Outcome.Kind.SUCCESS,
                "pressed 5 (already selected, so nothing needed to change)");
        is("an empty answer", Outcome.Kind.UNCERTAIN, "");
        is("a null answer", Outcome.Kind.UNCERTAIN, null);
        is("a stall", Outcome.Kind.TIMED_OUT, "the model timed out");
        is("an unknown line is not a success", Outcome.Kind.UNCERTAIN, "something new the app has never said");
        String t = Outcome.tagged("pressed 5 (screen changed)");
        if (!t.startsWith("SUCCESS: ")) {
            System.out.println("FAIL the tagged line does not start with its verdict: " + t);
            failed++;
        } else {
            System.out.println("ok the tagged line carries the verdict");
        }
        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
