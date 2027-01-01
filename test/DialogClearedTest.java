import com.freeslide.Timers;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A dialog that is answered stops holding the run, and a timer is read from a row that is about the timer.
 *
 * 1.44.82, dialog row: the prompt was named correctly at 16:05:25, the owner had answered Allow at 16:05:22, and the
 * run then repeated "the run is waiting, not stopping" until he pressed STOP at 16:08:30 with no step taken. The record
 * of the dialog was never cleared when it went, because nothing watched for it going.
 *
 * Timer row, same build: the read-back said 245s of 420s asked while Clock's screen held 00:00:07. Three rounds have
 * now quoted 220, 226 and 245 seconds, none of them the timer, because the reading took the largest time on the screen
 * rather than the row that says "Timer".
 */
public class DialogClearedTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("if (systemWindow() == null && !seenPkg.isEmpty()) clearSystemDialog();"),
                "a window-set change with no system window in it clears the recorded dialog");
        int note = screen.indexOf("private void noteWindow(");
        String body = screen.substring(note, Math.min(screen.length(), note + 8000));
        ok(body.contains("clearSystemDialog();") && body.contains("if (Front.own(pkg, ownPackage())) {"),
                "and our own app coming back to the front clears it too");

        ok(com.freeslide.Permission.fromWindow("", "", "", "").isEmpty(),
                "an empty record is not a dialog, which is the sentence that parked a run with no prompt up");
        ok(screen.contains("if (!cls.toLowerCase(java.util.Locale.ROOT).contains(\"dialog\")) continue;"),
                "a system window has to say dialog in its class before it counts");
        ok(screen.contains("if (pkg.isEmpty() && seenClass.isEmpty()) return;"),
                "and a record with nothing in it is never stored");
        ok(Timers.timerRow("Timer for 7 seconds 00 00 07") == 7, "a timer row is read");
        ok(Timers.timerRow("3:40\\nTimer for 7 minutes") == 420, "and wins over a bare time on the same screen");
        ok(Timers.timerRow("Alarm 6:30\\n15:40\\nkeyboard") == 0,
                "a screen with no timer row gives no duration at all, instead of someone else's number");
        ok(Timers.timerRow("Timer\\n00:00:07") == 7, "a bare timer screen still reads its countdown");

        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("int showing = Timers.timerRow(readback);"),
                "and the run's read-back uses that row, not the largest time on the phone");

        System.out.println("  ok    dialog: cleared when answered; timer: read from the timer's own row");
        System.out.println("        " + checks + " checks");
    }
}
