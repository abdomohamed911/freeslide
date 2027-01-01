import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The gate's answer has exactly two shapes: "hard:" is a refusal, "confirm:" is a question. A bare sentence fell through
 * to the question branch, so the same home press was refused and then asked about, with the sentence as the card's body.
 */
public class GateAnswerShapeTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(!actions.contains("return Nav.wentHome(cmd);"), "the auto-home answer is never returned bare");
        ok(actions.contains("\"hard:\" + (Nav.unknownRefusal(blocked)"), "the auto-home answer is a refusal");
        ok(actions.contains("String reason = g.substring(8);"), "the question branch still assumes its own prefix");
        ok(actions.contains("g.startsWith(\"hard:\")"), "and the refusal branch is tested first");

        // Every other answer the gate can produce keeps the same shape.
        String gate = Files.readString(Path.of("app/src/main/java/com/freeslide/Gate.java"),
                StandardCharsets.UTF_8);
        ok(gate.contains("\"hard:"), "the gate speaks hard:");
        ok(actions.contains("\"confirm:\" + v.category"), "and confirm: for a question");

        // The dispatcher asks about a permission dialog itself, not only the observation path.
        int check = actions.indexOf("String askingNow = \"\";");
        ok(check > 0, "the dispatcher checks for a dialog");
        String block = actions.substring(check, Math.min(actions.length(), check + 700));
        ok(block.contains("Runner.permissionInFront("), "it uses the same one check");
        ok(block.contains("return Permission.refused(askingNow)"), "and refuses while it is up");
        ok(block.contains("Runner.notePermission(askingNow)"), "and records the state, so the card cannot say running");

        System.out.println("GateAnswerShapeTest: " + checks + " checks ok");
    }
}
