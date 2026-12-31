import com.freeslide.Safety;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The Control API obeys the same ask-first rules as a task.
 *
 * The failure this guards: an HTTP call types into a chat and presses send with nobody watching, so the
 * one rule the app makes everywhere else is skipped by the one door that has no screen. Enter can send a
 * message, so it is not navigation.
 */
public class ControlApiTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        // What Safety says about each command, with no element label, inside a messaging app.
        ok(Safety.of("enter", "com.whatsapp", "", "").group != Safety.Group.FREE,
                "Enter in a chat app is not free: it can send");
        ok(Safety.of("press", "com.whatsapp", "Send", "").group != Safety.Group.FREE,
                "a press on Send is not free either");
        ok(Safety.of("type", "com.whatsapp", "Password", "hunter2").group == Safety.Group.NEVER,
                "typing a password is never allowed, not even with a yes");
        ok(Safety.of("type", "com.bank", "Card number", "4111111111111111").group == Safety.Group.NEVER,
                "and neither is a card number");
        ok(Safety.of("tap", "com.android.settings", "Delete account", "").group != Safety.Group.FREE,
                "a tap on a destructive label is not free");
        ok(Safety.of("swipe", "com.android.settings", "", "").group == Safety.Group.FREE,
                "a swipe is navigation and stays free");
        ok(Safety.of("key", "com.android.settings", "", "").group == Safety.Group.FREE,
                "a key is navigation and stays free");

        // And the API asks before it acts, on every acting endpoint.
        String api = Files.readString(Path.of("app/src/main/java/com/freeslide/HttpApi.java"), StandardCharsets.UTF_8);
        ok(api.contains("Safety.of(act"), "the API consults Safety");
        ok(api.contains("Guard.check(label, s.foreground())"), "after Guard, which still runs first");
        for (String ep : new String[]{"press", "long", "type", "tap", "enter", "swipe", "drag", "key"}) {
            ok(api.contains("act.equals(\"" + ep + "\")"), "/" + ep + " is inside the gate");
        }
        ok(api.contains("This needs your approval, and nothing is watching this screen"),
                "and a refusal says why, and where to run it instead");
        ok(api.contains("Safety.Group.FREE"), "only a free action passes");

        // A task nobody could verify is not a task that worked.
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"), StandardCharsets.UTF_8);
        ok(runner.contains("could not verify it"), "the unverified ending says so");
        int at = runner.indexOf("could not verify it");
        ok(runner.indexOf("end = Journal.State.FAILED", at) > 0, "and it ends FAILED");

        System.out.println("  ok    control api: every acting endpoint asks Safety, Enter included, and an unverified task ends FAILED");
        System.out.println("        " + checks + " checks");
    }
}
