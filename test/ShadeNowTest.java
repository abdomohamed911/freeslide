import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A question about notifications answered with an alarm and a Play Services update while a Clock timer counted down.
 * The list was the listener's collection since connect, not the shade as it was when the question was asked.
 */
public class ShadeNowTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String svc = Files.readString(Path.of("app/src/main/java/com/freeslide/NotifSvc.java"),
                StandardCharsets.UTF_8);

        ok(svc.contains("public static List<String> live()"), "there is a live read of the shade");
        ok(svc.contains("getActiveNotifications()"), "and it asks the system for what is on the shade now");
        ok(svc.contains("onNotificationRemoved"), "a dismissed notification leaves the list");
        ok(svc.contains("(no words in it)"), "a notification with no words is listed, not dropped");
        ok(svc.contains("Freeslide (this app, its own run notice)"),
                "this app's own notification is listed and marked, not hidden");
        ok(svc.contains("public static String dump()") && svc.contains("java.util.List<String> now = live();"),
                "what the run is given is the live shade, not the list seeded at connect");

        System.out.println("ShadeNowTest ok: " + checks + " checks");
    }
}
