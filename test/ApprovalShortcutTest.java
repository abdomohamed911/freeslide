import com.freeslide.Approval;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The "the app and the control are the ones the question named" shortcut in Actions skipped Approval.valid, so an
 * approval could be reused without the screen, the task and the age being checked. These are the failing cases first.
 */
public class ApprovalShortcutTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        long now = 1_000_000L;
        long minute = 60_000L;
        String screen = "fp-1";
        String task = "chat|open settings";

        // Allow once on an unchanged screen, inside the minute, on the same task: still works.
        ok(Approval.valid(screen, screen, task, task, now - 5_000L, now, minute),
                "a fresh answer on the same screen and task stands");

        // The hole: a screen that has moved is not the screen the question was asked about.
        ok(!Approval.valid(screen, "fp-2", task, task, now - 5_000L, now, minute),
                "a different screen invalidates the answer");
        // A different task is a different question.
        ok(!Approval.valid(screen, screen, task, "chat|open chrome", now - 5_000L, now, minute),
                "a different task invalidates the answer");
        // The 60 second limit still applies.
        ok(!Approval.valid(screen, screen, task, task, now - minute - 1, now, minute),
                "an answer older than the limit does not stand");
        // No stamped screen is never valid: there is nothing to compare.
        ok(!Approval.valid("", screen, task, task, now - 5_000L, now, minute),
                "an answer with no screen behind it does not stand");

        // And the shortcut in Actions has to ask.
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        int at = actions.indexOf("ask: the app, the control, the screen and the task");
        ok(at > 0, "the shortcut exists");
        String before = actions.substring(Math.max(0, at - 1600), at);
        ok(before.contains("Approval.valid("), "the shortcut checks Approval.valid before it stands");
        ok(before.contains("askedFingerprint"), "it compares the screen the question was asked on");
        ok(before.contains("askedTask"), "it compares the task");
        ok(before.contains("askedAtMs"), "it compares the age");

        System.out.println("ApprovalShortcutTest: " + checks + " checks ok");
    }
}
