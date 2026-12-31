import com.freeslide.Deadline;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The one deadline.
 *
 * The failure this guards: a 45 second ceiling that reaches nothing, so the answer takes a minute and
 * twelve seconds. Every call on the answer path has to read its budget from here.
 */
public class DeadlineTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        long t0 = 1_000_000L;
        long end = t0 + Deadline.ANSWER_MS;

        ok(Deadline.ANSWER_MS == 45000, "the ceiling is 45 seconds");
        ok(!Deadline.expired(end, t0), "nothing is expired at the start");
        ok(Deadline.expired(end, end), "it is expired at the deadline");
        ok(Deadline.expired(end, end + 1), "and after it");
        ok(Deadline.left(end, t0) == 45000, "the whole time is left at the start");
        ok(Deadline.left(end, end + 5000) == 0, "left never goes below zero");
        ok(Deadline.left(0, t0) == -1, "no deadline is -1, not a guess");

        ok(Deadline.budget(0, t0, 100000) == 100000, "with no deadline a call keeps its own timeout");
        ok(Deadline.budget(end, t0, 20000) == 20000, "with 45 seconds left, a 20 second call keeps its 20");
        ok(Deadline.budget(end, end - 5000, 100000) == 5000, "with 5 seconds left, a 100 second call gets 5");
        ok(Deadline.budget(end, end, 20000) == 0, "at the deadline a call may not start: zero");
        ok(Deadline.budget(end, end - 100, 20000) == 500, "and a sliver of time is still at least half a second");

        // The wiring: the model and the search both read a deadline, and the answer path sets one.
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"), StandardCharsets.UTF_8);
        ok(model.contains("Deadline.budget("), "the model call takes its timeouts from the deadline");
        ok(model.contains("Deadline.expired("), "and refuses to start when the time is up");
        String web = Files.readString(Path.of("app/src/main/java/com/freeslide/Web.java"), StandardCharsets.UTF_8);
        ok(web.contains("search time is up"), "the search stops when the time is up");
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"), StandardCharsets.UTF_8);
        ok(main.contains("Model.deadline"), "the chat sets one deadline for the answer");

        System.out.println("  ok    one deadline: 45s, every call clamped to what is left, zero means stop");
        System.out.println("        " + checks + " checks");
    }
}
