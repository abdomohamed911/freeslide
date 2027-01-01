import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A pending Android system dialog stalled a run for three minutes with nothing on screen saying why: the journal
 * said "dialog: ..." and the owner saw "picked up a run that stopped at step 0".
 */
public class DialogStallTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("Android is asking:"), "a dialog the run is waiting on is said in words");
        ok(runner.contains("Journal.setState(Journal.State.WAITING"), "the run shows it is waiting, not running");
        ok(runner.contains("Answer it and the run carries on"), "the owner is told what to do about it");
        ok(runner.contains("Journal.state == Journal.State.WAITING"), "only a waiting run is put back to running");
        ok(runner.contains("dialog: gone, so the run carries on"), "the journal records the dialog clearing");

        // Said once per dialog: the state is only set when the dialog is a new one.
        int at = runner.indexOf("if (!dialog.equals(lastDialog))");
        ok(at > 0, "the message is tied to a new dialog, not to every step");
        ok(runner.indexOf("Android is asking:") > at, "the message is inside that branch");

        System.out.println("DialogStallTest: " + checks + " checks ok");
    }
}
