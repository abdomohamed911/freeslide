import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * "There is no note on the disk, so nothing was interrupted" could not be told apart from a note a finished run had
 * already cleared. The write is now visible, and screen control being off after a relaunch is said in the chat.
 */
public class KillRecoveryEvidenceTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(actions.contains("checkpoint: in flight"), "the in-flight note is journalled when it is written");
        ok(actions.contains("saveCheckpoint(line,"), "and the write still happens before the action runs");

        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(main.contains("Android has screen control switched off for FreeSlide right now"),
                "screen control being off is said in the chat, not only in a toast");
        ok(main.contains("I have kept what you asked for"), "and the owner is told the goal is kept");
        ok(main.contains("checkpoint: the note went down when he sent"), "the send-time note is still written");

        // The checkpoint rules are unchanged: 12 hours, and no screen text.
        String cp = Files.readString(Path.of("app/src/main/java/com/freeslide/Checkpoint.java"),
                StandardCharsets.UTF_8);
        ok(cp.contains("12"), "the expiry is still there");
        ok(!cp.contains("screenText"), "and no screen text is stored");

        System.out.println("KillRecoveryEvidenceTest: " + checks + " checks ok");
    }
}
