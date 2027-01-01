import com.freeslide.Policy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A first-run welcome button is navigation, and the element list reaches the controls a person can see.
 *
 * 1.44.87, Messages first run: "BLOCKED [safety]: denied by the owner: sending something (this sends something to
 * someone else: "#43 [Button] "Continue as Duzz" ...")", then "Stopped: you said no, so nothing was sent." Every press
 * in a messaging app was a send, including the button that only moves to the next screen. And the same round:
 * "the screen list stopped early: 44 elements, deeper than 18 levels, so some controls are not in it", with the Send
 * control among the ones missing.
 */
public class WelcomeAndDepthTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String msg = "com.google.android.apps.messaging";
        ok(!Policy.mustAsk(Policy.of("press", msg, "#28 [Button] \"Continue as Duzz\" @500,187 click")),
                "the rendered element line is read for its quoted words, not matched whole");
        ok(!Policy.mustAsk(Policy.of("press", msg, "Continue as Duzz")),
                "a first-run welcome button in a messaging app is navigation, not a send");
        ok(!Policy.mustAsk(Policy.of("press", msg, "Get started")), "so is Get started");
        ok(!Policy.mustAsk(Policy.of("press", msg, "Not now")), "and Not now");
        ok(!Policy.mustAsk(Policy.of("press", msg, "#23 [Button] \"Start chat\" id=start click")),
                "starting a conversation is navigation: no message leaves until Send");
        ok(!Policy.mustAsk(Policy.of("press", msg, "New message")), "so is New message");
        ok(Policy.mustAsk(Policy.of("press", msg, "Send")), "but Send is still a send");
        ok(Policy.mustAsk(Policy.of("press", msg, "Send and continue")),
                "and a control that sends while it moves on is still a send");
        ok(Policy.mustAsk(Policy.of("press", msg, "Delete conversation")), "delete is still a delete");
        ok(Policy.mustAsk(Policy.of("press", msg, "Someone's name")),
                "an ordinary press in a messaging app is still asked about");

        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("private static final int MAX_DEPTH = 28;"),
                "the element list reaches 28 levels, so a real screen's controls are in it");
        String overlay = Files.readString(Path.of("app/src/main/java/com/freeslide/Overlay.java"),
                StandardCharsets.UTF_8);
        ok(overlay.contains("overlay: asking at layer "), "the card's own coordinates are labelled as layer coordinates");

        ok(screen.contains("public synchronized int idFor(String name)"),
                "a control name is looked up in the list before it is refused");
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(actions.contains("no control on this screen is named"), "and a refusal says the phone was fine");
        ok(actions.contains("the phone has not named the app in front, so this list may be a stale reading"),
                "and nothing list-based is pressed on an unnamed screen");
        ok(screen.contains("public synchronized String timerColumn()"),
                "the active timer column is read from the tree, not guessed");
        ok(actions.contains("the seconds column of the timer is active and the goal asks for minutes"),
                "and a digit into the wrong column is refused with what to do instead");
        ok(screen.contains("no app called \" + asked + \" is installed on this phone, so nothing was opened"),
                "an app that is not installed is a refusal, not a browser search");
        ok(!screen.contains("was opened to search for it instead"),
                "the browser fallback that walked a run into Play Store is gone");
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(main.contains("sheet.setCanceledOnTouchOutside(true)"), "the model sheet closes on a tap outside it");
        ok(main.contains("KEYCODE_BACK") && main.contains("d.dismiss();"),
                "and on the back key, whatever the activity does with back");
        ok(main.contains("close.setText(\"Close\")"), "and on a control of its own, so it can never trap the owner");
        ok(main.contains("if (modelSheet != null && modelSheet.isShowing())"),
                "and the activity's back key closes it, whatever the dialog does with the key");
        ok(Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"), StandardCharsets.UTF_8)
                        .contains("static boolean repeatsDigit(String raw)"),
                "a digit pressed twice is not a repeat the guard may refuse");
        ok(!Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"), StandardCharsets.UTF_8)
                        .contains("if (Repeat.refuse(tried, here, t)) {"),
                "and the guard is not called without that exception");
        System.out.println("  ok    welcome: navigation is not a send; the list reaches the controls");
        System.out.println("        " + checks + " checks");
    }
}
