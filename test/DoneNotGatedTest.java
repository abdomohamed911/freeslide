import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Rep 3 on 1.44.70: the model reached the launcher, said done, and the app sent the phone home and asked permission for it.
 * done is a statement that the task finished, not an action on the phone.
 */
public class DoneNotGatedTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        int setAt = actions.indexOf("public static boolean isBookkeeping(String cmd)");
        ok(setAt > 0, "bookkeeping is a named set");
        int setEnd = actions.indexOf("}", setAt);
        String set = actions.substring(setAt, setEnd > setAt ? setEnd : Math.min(actions.length(), setAt + 500));
        ok(set.contains("\"done\""), "done is bookkeeping, so it is never gated");
        ok(set.contains("\"fail\""), "fail is a statement too");
        ok(set.contains("\"stop\""), "and so is stop");
        ok(!set.contains("\"press\""), "a press is still an action");
        ok(!set.contains("\"open\""), "opening is still an action");
        int gate = actions.indexOf("if (isBookkeeping(cmd)) return null;");
        int stateGate = actions.indexOf("AgentState.mayDispatch(Journal.agent)");
        ok(gate > 0 && stateGate > gate, "bookkeeping is decided before the dispatcher gate");

        // Stopping under a card is a stop, not a denial, and the journal says which.
        ok(actions.contains("answer == -1 || Runner.stopped()"), "a stop under the card is a stop");
        ok(actions.contains("nothing at all, the card was not answered in 120s"),
                "the journal distinguishes a denial, a stop and no answer at all");

        // The connection test is the one request allowed while the tier is unknown.
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"),
                StandardCharsets.UTF_8);
        ok(model.contains("private static volatile boolean testing"), "the test has its own flag");
        ok(model.contains("if (testing) return Routing.eligible(model, true, Prefs.baseUrl(), Prices.Tier.PAID)"),
                "the test is eligible whatever the tier says");
        ok(model.contains("testing = true;") && model.contains("testing = false;"), "the flag is set and cleared");
        ok(model.contains("} finally {") , "and cleared in a finally, so a throw cannot leave it on");

        System.out.println("DoneNotGatedTest: " + checks + " checks ok");
    }
}
