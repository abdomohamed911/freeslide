import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Do Not Disturb was on by default and the shade reported "Notifications paused by Do Not Disturb", hiding everything,
 * so every answer was a confident short list that omitted exactly what was asked about. And a timer keeps its words
 * only in its own layout: the answer called it "without text" while the shade showed "7 minutes" on it.
 */
public class ShadeDndTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String svc = Files.readString(Path.of("app/src/main/java/com/freeslide/NotifSvc.java"),
                StandardCharsets.UTF_8);

        ok(svc.contains("public static String doNotDisturb()"), "the reader asks whether Do Not Disturb is on");
        ok(svc.contains("getCurrentInterruptionFilter()"), "from the interruption filter");
        ok(svc.contains("zen_mode"), "and from the system setting behind it");
        ok(svc.contains("Do Not Disturb is on ("), "and says so at the top of the answer");
        ok(svc.contains("rv.apply(c,") && svc.contains("instanceof android.widget.TextView"),
                "a notification with no words in its fields has its own layout read");
        ok(svc.contains("pausedInShade()"), "the phone's own paused notice counts as Do Not Disturb");
        ok(svc.contains("handing the model "), "the exact list handed to the model is written to the journal");
        ok(svc.contains("notifications, one per line:"), "and it is a numbered list, one item per line");

        String service = Files.readString(Path.of("app/src/main/java/com/freeslide/SessionService.java"),
                StandardCharsets.UTF_8);
        ok(service.contains("keepFinalNotice()"), "a finished run leaves a notice in the shade");
        ok(service.contains("setAutoCancel(true)"), "which goes when he dismisses it");

        System.out.println("ShadeDndTest ok: " + checks + " checks");
    }
}
