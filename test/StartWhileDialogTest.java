import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The window between the send and the run's first step is on the record, and a dialog in it is named.
 *
 * The 1.44.75 round: the goal went in at 15:07:55, a background dialog was up from 15:08:03 to 15:08:39, and the first
 * journal line after the send was "15:08:36 checkpoint: picked up a run that stopped at step 0" with nothing in
 * between, on either page. The run did not stop at the dialog; it had not started, because the goal is read as a task
 * or a question by a model call first, and the run clears the journal when it begins. So the wait was invisible and
 * the dialog in it unnamed.
 */
public class StartWhileDialogTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static String read(String p) throws Exception {
        return Files.readString(Path.of(p), StandardCharsets.UTF_8);
    }

    public static void main(String[] a) throws Exception {
        String journal = read("app/src/main/java/com/freeslide/Journal.java");
        ok(journal.contains("public static volatile String beforeRun"),
                "the journal carries the line from before the run");

        String main = read("app/src/main/java/com/freeslide/MainActivity.java");
        int think = main.indexOf("private void think(");
        ok(think > 0, "the send path is think()");
        String body = main.substring(think, Math.min(main.length(), think + 3000));
        int before = body.indexOf("Journal.beforeRun =");
        int triage = body.indexOf("Model.triage(");
        ok(before > 0 && triage > before, "it is set before the call that reads the goal as a task");
        ok(body.contains("Runner.permissionInFront("), "a dialog in front is looked for in that window");
        ok(body.contains("Journal.setState(Journal.State.WAITING, Permission.say(askingNow))"),
                "and the chat says what is being asked while the goal is read");

        String runner = read("app/src/main/java/com/freeslide/Runner.java");
        int clear = runner.indexOf("Journal.clear();");
        int write = runner.indexOf("Journal.line(\"start: \" + Journal.beforeRun)");
        ok(clear > 0 && write > clear, "the run writes that line back after its own clear");
        ok(runner.contains("Journal.beforeRun = \"\";"), "and does not carry it into a second run");

        System.out.println("  ok    start: the wait before a run is on the record, and a dialog in it is named");
        System.out.println("        " + checks + " checks");
    }
}
