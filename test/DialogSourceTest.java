import com.freeslide.Permission;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A system dialog that belongs to no app still reaches the record.
 *
 * The 1.44.79 round carried this line into the run: "window: from before this run started:
 * com.google.android.inputmethod.latin|android.widget.LinearLayout|normal keyboard|". The listener was alive and
 * recording, and what it had recorded was the soft keyboard, not the "Let app always run in background?" prompt that
 * was up for forty seconds. The prompt reports no package, and the listener was dropping every event with an empty
 * package, which is exactly the shape a system prompt has. The keyboard, which does have one, was kept.
 */
public class DialogSourceTest {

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
        ok(!screen.contains("if (pkg.isEmpty() || Front.own(pkg, ownPackage())) return;"),
                "an event with no package is no longer dropped");
        ok(screen.contains("if (Front.own(pkg, ownPackage())) {") && screen.contains("clearSystemDialog();"),
                "only our own windows are skipped, and one of them clears the recorded dialog");
        ok(screen.contains("noteWindow(event);") && screen.contains("TYPE_WINDOWS_CHANGED"),
                "windows-changed is noted as well as window-state-changed");
        ok(screen.contains("public static String lastDialogLine()"), "the newest dialog is carried separately");
        ok(screen.contains("if (pkg.isEmpty() && Permission.fromWindow(pkg, seenClass, seenTitle, seenButtons).isEmpty())"),
                "an empty package is accepted when the record reads as a dialog");

        ok(!Permission.fromWindow("", "android.app.AlertDialog", "Let app always run in background?", "Deny / Allow")
                        .isEmpty(),
                "and a dialog with no package is still named from its class and words");
        ok(Permission.fromWindow("", "android.widget.LinearLayout", "normal keyboard", "").isEmpty(),
                "while a keyboard with no package is not called a dialog");

        String runner = read("app/src/main/java/com/freeslide/Runner.java");
        ok(runner.contains("Screen.lastDialogLine()"), "the run carries the dialog, not whatever came last");

        System.out.println("  ok    dialog: an empty package is recorded, named from class and words, and carried");
        System.out.println("        " + checks + " checks");
    }
}
