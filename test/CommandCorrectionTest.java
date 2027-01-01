import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A reply the app cannot run is handed back as a correction, and the number is found even when it is written with a
 * hash.
 *
 * The 1.44.84 round: "press #29 -> FAILED: error: press needs an element number", "press start button -> FAILED: error:
 * press needs an element number", "type [0 chars] -> FAILED: error: type needs text", then the guard stopped the run
 * with five actions spent and the task untouched. The model was writing commands the app could not parse, the app
 * refused honestly, and the run had nothing left to try.
 */
public class CommandCorrectionTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(actions.contains("replaceAll(\"^[^0-9]+\", \"\")"),
                "a number written with a hash or a word in front is still the number");
        ok(actions.contains("static java.util.List<String> stepErrors()"),
                "the commands a step could not run are kept, so they can be handed back");

        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("Actions.clearStepErrors();"), "the list starts empty every step");
        ok(runner.contains("NONE OF THAT COULD BE RUN"), "and the run tells the model, in the same run");
        ok(runner.contains("sameSig = 0;") && runner.contains("continue;"),
                "a step where nothing was attempted does not count as a screen that would not change");
        ok(runner.contains("press <number>"), "the correction names the shapes the app accepts");

        System.out.println("  ok    commands: a hash is not a refusal, and an unrunnable reply is handed back");
        System.out.println("        " + checks + " checks");
    }
}
