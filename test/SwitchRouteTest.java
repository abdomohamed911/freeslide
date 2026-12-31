import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * OPEN THE SWITCH worked on 1.44.45 and landed on the accessibility list again on 1.44.50. The catch in
 * openScreenDetail swallowed the reason, so the journal said nothing and the only way to tell was to guess.
 */
public class SwitchRouteTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String setup = Files.readString(Path.of("app/src/main/java/com/freeslide/Setup.java"),
                StandardCharsets.UTF_8);
        String activity = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupActivity.java"),
                StandardCharsets.UTF_8);

        ok(setup.contains("resolveActivity"), "the detail page is resolved before it is started");
        ok(setup.contains("nothing answers the detail page for "), "and the journal says when nothing can open it");
        ok(setup.contains("did not open ("), "or which exception stopped it");
        ok(setup.contains("opened the detail page for "), "and when it did open, which component it opened");

        ok(activity.contains("keepSaveInView()"), "the key box keeps Save in view");
        ok(activity.contains("requestRectangleOnScreen"), "by scrolling the page to it when the keyboard opens");

        System.out.println("SwitchRouteTest ok: " + checks + " checks");
    }
}
