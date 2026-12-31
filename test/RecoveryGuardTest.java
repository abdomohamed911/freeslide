import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 1.44.43 died on every relaunch after a mid-run kill: "Freeslide keeps stopping", then it would not open at all, so
 * the interrupted card and its STOP were unreachable. Whatever the note says, the app has to open.
 */
public class RecoveryGuardTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);

        ok(main.contains("recoverFromNote();"), "the recovery work is a method of its own");
        ok(main.contains("} catch (Throwable t) {") && main.contains("recovery: it failed with "),
                "the recovery work runs inside a guard that says what happened");
        ok(main.contains("Journal.line(Crash.stack(t));"),
                "the guard writes the whole trace to the journal, so the next kill names the fault");
        ok(main.contains("drawTaskCard();"), "the card is drawn by its own method");
        ok(main.contains("task card: it could not be drawn: "),
                "and a card that cannot be drawn is hidden instead of taking the app down");

        System.out.println("RecoveryGuardTest ok: " + checks + " checks");
    }
}
