import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * One sentence, one home, and every surface draws from that home.
 *
 * Three times on 1 January a fix was written, compiled and never drawn: the screen-control sentence went into
 * MainActivity.onResume while the card and wizard drew Setup.explain; the dialog sentence was matched against a whole
 * rendered line; the timer line was built from the intent rather than the screen. Each time a source-scanning test
 * passed, because the call existed somewhere. This test asks the other question: for each sentence that must agree on
 * every surface, how many copies of it exist, and does each surface draw from the one copy.
 */
public class OneTextTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static List<Path> sources() throws Exception {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.walk(Path.of("app/src/main/java/com/freeslide"))) {
            s.filter(p -> p.toString().endsWith(".java")).forEach(out::add);
        }
        return out;
    }

    /** How many files contain the sentence, which is the question: one home means one file. */
    static int files(String needle) throws Exception {
        int n = 0;
        for (Path p : sources()) {
            if (Files.readString(p, StandardCharsets.UTF_8).contains(needle)) n++;
        }
        return n;
    }

    static int copies(String needle) throws Exception {
        int n = 0;
        for (Path p : sources()) {
            String src = Files.readString(p, StandardCharsets.UTF_8);
            int i = -1;
            while ((i = src.indexOf(needle, i + 1)) >= 0) n++;
        }
        return n;
    }

    public static void main(String[] a) throws Exception {
        ok(copies("Screen control is off in Android's own list") == 1,
                "the screen-control sentence exists once, in Setup.recovery (" + copies("Screen control is off in Android's own list") + ")");
        ok(copies("Android is asking about ") == 1,
                "the dialog sentence exists once, in Permission.say (" + copies("Android is asking about ") + ")");
        // The waiting sentence is built in one function and drawn from there; a comment that quotes it
        // does not count as a second home, so what is checked is that the run calls that function.
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("Park.began(") && runner.contains("Park.answered("),
                "the run draws both ends of the wait from Park");

        String wizard = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupWizardActivity.java"),
                StandardCharsets.UTF_8);
        ok(wizard.contains("Setup.recovery(this)"), "the wizard draws the long sentence from its one home");
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(main.contains("warn.setText(Setup.recovery(this))"), "and so does the card");

        System.out.println("  ok    one text: three sentences, one home each, and both surfaces draw from it");
        System.out.println("        " + checks + " checks");
    }
}
