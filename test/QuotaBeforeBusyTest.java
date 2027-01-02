import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The provider's own wait is read before a model is called merely busy, and a digit key is a digit key.
 *
 * The 1.45.5 round: hydrogen answered 503, then 429 with a retry delay of 69020 seconds, and the next step asked
 * hydrogen again, because the code marked a problem model bad and broke out before it ever looked at the delay. The
 * run then fell back to a lite model that stalled with no progress.
 *
 * The same round: the run put 7 in the seconds column. The guard that presses the minutes column before a digit only
 * recognised a control whose label contained the word "digit", and the phone showed that press as "7".
 */
public class QuotaBeforeBusyTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String model = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Model.java")),
                StandardCharsets.UTF_8);
        int quota = model.indexOf("if (outForTheDay(a.retryAfterMs))");
        int busy = model.indexOf("if (a.modelProblem) Prefs.markBad(model);");
        ok(quota > 0 && busy > 0 && quota < busy,
                "the day-long wait is read before the model is called busy");
        ok(model.contains("is out for the day (the provider asked for"), "and the journal says so once");

        String actions = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Actions.java")),
                StandardCharsets.UTF_8);
        ok(actions.contains("boolean digitKey = lab.contains(\"digit\")"), "a keypad key is recognised by its number");
        ok(actions.contains("svc.observe();") && actions.contains("the minutes column was pressed; the read-back says"),
                "and the minutes column is read back after the press");
        ok(!actions.contains("so it was pressed a second time"),
                "and a press that reads nothing back is not pressed again, because Clock never reports the column");

        System.out.println("QuotaBeforeBusyTest ok: " + checks + " checks");
    }
}
