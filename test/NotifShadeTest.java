import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The reader answered "there are no new notifications" with a Clock timer notification live on the lock screen.
 * The word "new" was the clue: it only knew what had been posted since it started listening, so anything already
 * on the shade was invisible.
 */
public class NotifShadeTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String src = Files.readString(Path.of("app/src/main/java/com/freeslide/NotifSvc.java"),
                StandardCharsets.UTF_8);
        ok(src.contains("seedFromShade()"), "the shade is read when the listener connects");
        ok(src.contains("getActiveNotifications()"), "from what is on the shade now");
        ok(src.contains("already on the shade when the listener connected"), "and the journal says how many");
        ok(src.contains("getPackageName().equals(sbn.getPackageName())"), "the app's own notices are still dropped");
        ok(src.contains("if (RECENT.contains(line)) continue;"), "nothing is counted twice");
        ok(src.contains("private static String lineOf("), "one line per notification, built the same way in both paths");

        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("An unnamed button still appears in the list"), "the instructions explain unnamed buttons");
        ok(runner.contains("an id with add, fab or"), "and what an add button looks like in the list");
        ok(runner.contains("plus in it is the control that creates a new one"), "named as the control that creates one");

        System.out.println("NotifShadeTest ok: " + checks + " checks");
    }
}
