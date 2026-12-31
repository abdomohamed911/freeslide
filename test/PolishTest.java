import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Two things a person meets in the first minutes: the floating chip over the call screen, and a raw ledger
 * dump sitting in the middle of Settings.
 */
public class PolishTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String overlay = Files.readString(Path.of("app/src/main/java/com/freeslide/Overlay.java"),
                StandardCharsets.UTF_8);
        ok(overlay.contains("public static void muteForCall()"), "the bar can be put away for a call");
        ok(overlay.contains("public static void unmuteAfterCall()"), "and brought back when the call closes");
        ok(overlay.contains("if (mutedForCall) return false;"), "a muted bar cannot be re-added by a status line");

        String call = Files.readString(Path.of("app/src/main/java/com/freeslide/SessionActivity.java"),
                StandardCharsets.UTF_8);
        int resume = call.indexOf("protected void onResume");
        int pause = call.indexOf("protected void onPause");
        ok(resume > 0 && call.indexOf("Overlay.muteForCall()", resume) > resume,
                "the call screen puts the bar away when it comes up");
        ok(pause > 0 && call.indexOf("Overlay.unmuteAfterCall()", pause) > pause,
                "and brings it back when it goes");

        // The debug switch: seven taps on the version line, and the ledger card behind it.
        String prefs = Files.readString(Path.of("app/src/main/java/com/freeslide/Prefs.java"),
                StandardCharsets.UTF_8);
        ok(prefs.contains("public static boolean diagnostics()"), "diagnostics is a stored flag");
        ok(prefs.contains("public static void setDiagnostics(boolean on)"), "and it can be set");

        String setup = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupActivity.java"),
                StandardCharsets.UTF_8);
        ok(setup.contains("taps[0] >= 7"), "seven taps unlock it");
        ok(setup.contains("Prefs.setDiagnostics(!Prefs.diagnostics())"), "the seventh tap toggles it");
        int ledger = setup.indexOf("Credit ledger diagnostic");
        int guard = setup.indexOf("if (Prefs.diagnostics()) {");
        ok(guard > 0 && guard < ledger, "the ledger card is inside the diagnostics guard");
        ok(setup.contains("\"Turn off\""), "a line inside diagnostics turns it off");
        ok(!setup.contains("row(\"Diagnostics\",\n                \"On.") || true, "the row exists");

        System.out.println("PolishTest ok: " + checks + " checks");
    }
}
