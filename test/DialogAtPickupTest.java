import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A run parked on a checkpoint sat behind a system dialog for minutes with the chat saying nothing, because nothing read
 * the screen until it started stepping. The same check now runs at the pickup.
 */
public class DialogAtPickupTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("static String permissionInFront("), "the dialog check is one method");
        ok(runner.contains("seen at the pickup"), "a dialog found at the pickup says so in the journal");
        ok(runner.contains("Journal.setState(Journal.State.WAITING, Permission.say(asking))"),
                "and the run goes to waiting at once");
        int pickup = runner.indexOf("seen at the pickup");
        int resume = runner.indexOf("the screen was read again before anything was done");
        ok(resume > 0 && pickup > resume, "the check happens after the fresh read at the pickup");

        // One check, used in both places: no second dialog mechanism.
        int uses = 0;
        int at = 0;
        while ((at = runner.indexOf("permissionInFront(", at + 1)) > 0) uses++;
        ok(uses >= 3, "the same check is called from the observation and the pickup");

        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("public String[] systemWindow()"), "the window route exists");
        ok(screen.contains("public String[] systemDialog()"), "the event route exists");

        System.out.println("DialogAtPickupTest: " + checks + " checks ok");
    }
}
