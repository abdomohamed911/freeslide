import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The version line was added in onCreate and build() calls rows.removeAllViews(), so it was wiped before the page was
 * drawn: the tester scrolled the whole of Settings and found no version anywhere.
 */
public class VersionVisibleTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String setup = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupActivity.java"),
                StandardCharsets.UTF_8);
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        String grounded = Files.readString(Path.of("app/src/main/java/com/freeslide/Grounded.java"),
                StandardCharsets.UTF_8);
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"),
                StandardCharsets.UTF_8);

        int build = setup.indexOf("private void build() {");
        int add = setup.indexOf("versionLine.setText(\"Freeslide \" + Version.line())");
        ok(build > 0 && add > build, "the version line is added inside build(), after rows are cleared");
        ok(setup.indexOf("rows.removeAllViews();", build) < add, "and after the rows are cleared");

        ok(main.contains("freeslide \" + Version.line() + \" starting on \""), "the journal names the version on start");

        ok(grounded.contains("private static final String[] CANDIDATES"), "the grounded call walks candidate models");
        ok(grounded.contains("static void notFound("), "and records a 404 per model");
        ok(grounded.contains("answered HTTP \" + r.status"), "and logs the HTTP status of a refusal");

        ok(model.contains("that list is the answer"), "the chat prompt says the notification list is the answer");

        System.out.println("VersionVisibleTest ok: " + checks + " checks");
    }
}
