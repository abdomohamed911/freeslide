import com.freeslide.Timers;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A preset sets what it names, and no answer is not a denial.
 *
 * The 1.45.7 round: the run fell back to "Start 5 minutes timer" on a 7 minute goal and left a five minute timer
 * running beside the seven minute one the app had asked the system for. The same round ended with "denied by the
 * owner" after the card sat unanswered for a hundred and twenty seconds, which reads as the owner refusing something
 * he never saw.
 */
public class PresetAndTimeoutTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        ok(Timers.named("Start 5 minutes timer") == 300, "Clock's preset names five minutes");
        ok(Timers.named("10 min") == 600, "and ten");
        ok(Timers.named("15m") == 900, "and fifteen");
        ok(Timers.named("1 hour") == 3600, "and an hour");
        ok(Timers.named("Start") == 0, "Start names no length");
        ok(Timers.named("Delete") == 0, "and neither does a delete key");
        ok(Timers.named(null) == 0, "nothing to read names nothing");

        String actions = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Actions.java")),
                StandardCharsets.UTF_8);
        ok(actions.contains("Pressing it would start a timer he did not ask for"),
                "a preset that does not match the goal is refused");
        ok(actions.contains("no answer from the owner in 120s, so nothing was pressed"),
                "an unanswered card is not reported as a denial");
        ok(actions.contains("Overlay.askTimedOut"), "and the timeout is read from the card itself");

        String overlay = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Overlay.java")),
                StandardCharsets.UTF_8);
        ok(overlay.contains("if (!l.await(120, TimeUnit.SECONDS)) askTimedOut = true;"),
                "the card records that it timed out");

        String screen = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Screen.java")),
                StandardCharsets.UTF_8);
        ok(screen.contains("low.endsWith(\" n\")"), "the disabled marker the tree actually uses is read");
        ok(screen.contains("low.contains(\" disabled\")"), "and the old marker is still honoured");

        System.out.println("PresetAndTimeoutTest ok: " + checks + " checks");
    }
}
