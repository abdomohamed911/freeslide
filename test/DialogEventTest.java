import com.freeslide.Permission;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A dialog is named from the accessibility event, because the window walk answers nothing while one owns the screen.
 *
 * The 1.44.76 round: send at 15:19:52, the dialog up from 15:19:58 for 45 seconds, and at 15:20:40 the journal says
 * "foreground: no application window answered yet, so the app in front is unknown". The window list gives no window
 * at all while a system dialog owns the screen, so the naming cannot come from walking windows: it has to come from
 * the event stream, which carries the dialog's package, class and words even when nothing else answers.
 */
public class DialogEventTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static String read(String p) throws Exception {
        return Files.readString(Path.of(p), StandardCharsets.UTF_8);
    }

    public static void main(String[] a) throws Exception {
        String screen = read("app/src/main/java/com/freeslide/Screen.java");
        int note = screen.indexOf("private void noteWindow(");
        ok(note > 0, "the window event is noted in one place");
        String body = screen.substring(note, Math.min(screen.length(), note + 3200));
        ok(body.contains("event.getText()"), "the event's own words are read, not only its source's tree");
        ok(body.contains("event.getClassName()"), "and its class, which a dialog always carries");
        ok(body.indexOf("event.getText()") < body.indexOf("AccessibilityNodeInfo src = event.getSource();"),
                "before the source is asked for, which is null for another app's dialog");
        ok(body.contains("if (title.length() == 0 && fromEvent.length() > 0) title.append(fromEvent);"),
                "so a dialog with no readable tree still has a title");
        ok(body.contains("window: a dialog appeared, as the event carried it: "),
                "and what the event carried is written once, so a round can tell a missing event from a silent one");
        ok(screen.contains("return new String[]{pkg, seenTitle, seenButtons, seenClass};"),
                "the recorded window carries its class to the reader");

        String runner = read("app/src/main/java/com/freeslide/Runner.java");
        ok(runner.contains("Permission.fromWindow(win[0], win.length >= 4 ? win[3] : \"\", win[1], win[2])"),
                "and the run hands the class to the classifier");

        ok(!Permission.fromWindow("com.example.app", "android.app.AlertDialog", "Let app always run in background?",
                "Allow / Don't allow").isEmpty(),
                "a dialog class with words is named, whatever package owns it");
        ok(Permission.fromWindow("com.example.app", "android.app.AlertDialog", "", "").isEmpty(),
                "but a dialog class with nothing in it is not guessed at");
        ok(!Permission.fromWindow("com.android.systemui", "", "Screen casting", "Allow once").isEmpty(),
                "the old route still names a system dialog from its package and words");

        System.out.println("  ok    dialog: named from the event stream, class included, and the event's words journaled");
        System.out.println("        " + checks + " checks");
    }
}
