import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The window the event stream carried survives the run's journal clear.
 *
 * Five rounds read the journal after the run and found no dialog line, and each round concluded the listener was
 * broken. The listener was writing the line; the run's own Journal.clear(), a second later, was erasing it. This holds
 * the carry and the ungated record: every distinct window is written once, exactly as the event carried it, whether or
 * not it reads as a dialog, so "no event arrived" and "event arrived and was wiped" can be told apart.
 */
public class WindowCarryTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("public static String lastWindowLine()"), "the newest window line is readable");
        int note = screen.indexOf("private void noteWindow(");
        String body = screen.substring(note, Math.min(screen.length(), note + 7000));
        ok(body.contains("Journal.line(\"window: \" + triple)"), "every distinct window is written as it arrived");
        ok(!body.contains("&& !Permission.fromWindow("),
                "and the record is not gated on the classification, which hid the erased line");
        ok(body.contains("windowsLogged < 40"), "with a cap, so a session cannot flood the log");

        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        int clear = runner.indexOf("Journal.clear();");
        int carry = runner.indexOf("Screen.lastWindowLine()");
        ok(clear > 0 && carry > clear, "the run reads that line back after its own clear");
        ok(runner.contains("window: no window was recorded by the event stream before this run started"),
                "and says so when there was none, so absence is a fact rather than a silence");
        ok(runner.contains("window: from before this run started: "), "and writes it when there was one");

        System.out.println("  ok    window: recorded ungated, carried across the clear, absence said out loud");
        System.out.println("        " + checks + " checks");
    }
}
