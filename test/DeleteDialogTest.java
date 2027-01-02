import com.freeslide.Safety;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A delete confirmation is asked about, whatever the pressed control says.
 *
 * The 1.45.3 round: the run opened Files, went into Download, long-pressed qa-delete-test.txt and reached Files' own
 * "Delete 1 file permanently?" with Cancel and Delete. FreeSlide's card never appeared. The safety check read the words
 * on the pressed control, and that press carried none it could place, so a permanent delete went through as
 * navigation. The dialog says what is about to happen, so the dialog is the evidence.
 */
public class DeleteDialogTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String files = "com.google.android.documentsui|com.android.internal.app.AlertActivity|"
                + "Delete 1 file permanently?|Cancel|Delete";
        ok(Safety.destructiveDialog(files), "Files' delete confirmation is a destructive dialog");
        ok(Safety.destructiveDialog("com.android.systemui|android.app.AlertDialog|Uninstall app?|Cancel|Uninstall"),
                "an uninstall confirmation is one too");
        ok(Safety.destructiveDialog("x|y|Empty trash?|Cancel|Empty trash"), "and emptying the trash");
        ok(!Safety.destructiveDialog("com.google.android.documentsui|com.android.documentsui.FilesActivity|"
                + "Downloads|Search|More options"), "an ordinary file list is not");
        ok(!Safety.destructiveDialog(""), "nothing to read is not a dialog");
        ok(!Safety.destructiveDialog(null), "and neither is nothing at all");

        String src = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Actions.java")),
                StandardCharsets.UTF_8);
        ok(src.contains("Safety.destructiveDialog(win)"), "the safety check consults the dialog in front");
        ok(src.contains("Screen.lastWindowAgeMs() < 180_000L"), "and only trusts a window seen a moment ago");
        ok(src.contains("pressed.startsWith(\"cancel\")"), "a way out of the dialog is not the delete");
        ok(src.contains("confirm:deleting something"), "and the card names what is about to happen");

        String screen = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Screen.java")),
                StandardCharsets.UTF_8);
        ok(screen.contains("public static long lastWindowAgeMs()"), "the window's age can be read");
        ok(screen.contains("public String readingText()"), "the reading in hand can be read as words");
        ok(src.contains("Safety.destructiveReading(reading)"), "and the confirmation is looked for there too");
        ok(Safety.destructiveReading("[3] \"Delete 1 file permanently?\" [4] \"Cancel\" [5] \"Delete\""),
                "a reading that holds the confirmation is one");
        ok(Safety.destructiveReading("[1] \"Uninstall app?\" [2] \"Cancel\" [3] \"OK\""),
                "and an uninstall confirmation");
        ok(!Safety.destructiveReading("[9] \"00\" [10] \"0 minutes\" [11] \"Start\" [12] \"Cancel\" "
                        + "[13] \"Delete\" [14] \"7\" [15] \"Alarm\""),
                "Clock's setup screen is not a delete confirmation, whatever words it holds");
        ok(!Safety.destructiveReading("[1] \"Delete me.txt\" [2] \"Cancel\""),
                "a file whose name says delete is not a confirmation");

        System.out.println("DeleteDialogTest ok: " + checks + " checks");
    }
}
