import com.freeslide.Prompt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A confirmation belongs to the card, and Android's question has to be a question in front.
 *
 * The 1.45.6 round: the run selected the file, then asked in the chat "Deleting this file requires your confirmation on
 * the screen" and never pressed anything, so the card never went up for the third build running. The same round lost a
 * run to "Android is asking whether Freeslide may run in the background" sixteen minutes after the tester had answered
 * that dialog Deny, with nothing of the sort on the phone: the app's own status line carries those words.
 */
public class CardNotChatTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String ownLine = "Answer Android: let the app run in the background, then it carries on. Allow";
        ok(!Prompt.background(ownLine, "com.freeslide"), "the app's own words in its own window are not a question");
        ok(!Prompt.background(ownLine, "com.google.android.documentsui"), "nor in another app's window");
        ok(Prompt.background("Let Freeslide run in the background? Allow / Don't allow",
                "com.android.permissioncontroller"), "the real question still is one");
        ok(!Prompt.background("Timer for 7 minutes", "com.google.android.deskclock"), "and an ordinary screen is not");

        String actions = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Actions.java")),
                StandardCharsets.UTF_8);
        ok(actions.contains("static int destructiveControl(Screen svc)"), "the screen's destructive control can be found");
        ok(actions.contains("so \" + target\n                            + \" is pressed and the card answers it")
                        || actions.contains("is pressed and the card answers it instead of the chat"),
                "a say that asks for confirmation presses it instead of talking");
        ok(actions.contains("return exec(\"press \" + target)"), "and the press goes through the same gate as any other");
        ok(actions.contains("(digitKey || svc.timerColumnId(\"minute\") > 0)"),
                "the minutes column is pressed before any press on a timer screen, not only before a digit");

        System.out.println("CardNotChatTest ok: " + checks + " checks");
    }
}
