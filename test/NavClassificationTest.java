import com.freeslide.Safety;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Round 1 on 1.44.68: pressing Home was escalated to an approval card, the card's body was a gate refusal, a STOP was
 * recorded as a denial, and a plan line was treated as an action. Navigation is not an ask and stopping is not a no.
 */
public class NavClassificationTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        // The phone's own navigation is free however it is sent.
        ok(Safety.of("press", "com.google.android.apps.nexuslauncher", "Home", "").group == Safety.Group.FREE,
                "pressing the Home button is navigation, not a question");
        ok(Safety.of("tap", "com.google.android.apps.nexuslauncher", "Back", "").group == Safety.Group.FREE,
                "tapping Back is navigation");
        ok(Safety.of("press", "com.google.android.apps.nexuslauncher", "Recents", "").group == Safety.Group.FREE,
                "pressing Recents is navigation");
        ok(Safety.of("key", "com.google.android.apps.nexuslauncher", "home", "").group == Safety.Group.FREE,
                "the home key is navigation");
        ok(Safety.of("press", "com.google.android.apps.nexuslauncher", "الرئيسية", "").group == Safety.Group.FREE,
                "Home in Arabic is navigation too");
        // A press that is not navigation still goes through the groups.
        ok(Safety.of("press", "com.whatsapp", "Send", "").group != Safety.Group.FREE,
                "a send is still not free");

        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(actions.contains("static boolean isBookkeeping"), "bookkeeping is a named set");
        ok(actions.contains("if (isBookkeeping(cmd)) return null"), "bookkeeping is never gated");
        ok(actions.contains("answer == -1"), "stopping is handled apart from denying");
        ok(actions.contains("stopped by the owner while the question was up"), "the journal says stopped, not denied");

        String overlay = Files.readString(Path.of("app/src/main/java/com/freeslide/Overlay.java"),
                StandardCharsets.UTF_8);
        ok(overlay.contains("public static int confirm("), "the answer is three-way");
        ok(overlay.contains("stoppedWhileAsking = true"), "hiding the card records a stop");

        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("seenPkg = pkg;\n            seenAt = System.currentTimeMillis();"),
                "a window is recorded even when its tree cannot be read");

        String askFile = Files.readString(Path.of("app/src/main/java/com/freeslide/Ask.java"),
                StandardCharsets.UTF_8);
        ok(askFile.contains("r.length() > 120"), "a long reason never becomes the question");

        ok(screen.contains("public String[] systemWindow()"), "the dialog is also found by enumerating windows");
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("Screen.I.systemWindow()"), "the run asks for the enumerated window too");

        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        int begin = main.indexOf("private void begin(");
        int ask = main.indexOf("askTier(chatId, g)");
        ok(begin > 0 && ask > begin, "the task path asks for the tier before it runs");

        System.out.println("NavClassificationTest: " + checks + " checks ok");
    }
}
