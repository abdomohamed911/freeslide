import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A launch reported done while the screen stayed on Settings: accepting the intent is not the app coming forward.
 */
public class OpenConfirmTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("waitForPackage(asked"), "a launch is confirmed by reading what is in front");
        ok(screen.contains("for (int attempt = 1; attempt <= 2; attempt++)"),
                "the recovery is bounded to one more attempt");
        ok(screen.contains("not in front after attempt"), "each failed attempt is in the journal");
        ok(screen.contains("so it did not come forward"), "giving up says plainly that it did not work");
        ok(screen.contains("Do not press anything expecting it to be there"),
                "the model is told not to act on a screen that is not there");
        System.out.println("OpenConfirmTest: " + checks + " checks ok");
    }
}
