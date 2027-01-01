import com.freeslide.SecondOpinion;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A quota refusal is a plain line, not a stack trace, and a disabled control says so.
 *
 * The 1.44.85 round printed "the quick check did not run: IllegalStateException: HTTP 429" followed by a full Java
 * trace into the owner's journal. And Clock's timer screen has three columns of which only the active one is enabled;
 * the run pressed 7, 0, 0 blind and got 77 minutes, because the element list did not say which column would take them.
 */
public class QuotaAndDisabledTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        // A provider status stays a fault, so the second opinion still steps aside after three in a row. What it
        // must not do is print a Java stack trace into the owner's journal.
        ok(!SecondOpinion.known("HTTP 429"), "an HTTP refusal is still counted as a fault");
        String decider = Files.readString(Path.of("app/src/main/java/com/freeslide/Decider.java"),
                StandardCharsets.UTF_8);
        ok(decider.contains("} else if (why.startsWith(\"HTTP \")) {"),
                "but the journal says it in one line instead of a stack trace");
        ok(decider.contains("the model answered \" + why"), "and names the status that came back");

        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("if (!enabled(n)) sb.append(\" disabled\");"),
                "a disabled control is marked in the element list");
        ok(screen.contains("private static boolean enabled(AccessibilityNodeInfo n)"),
                "read defensively, so a dead node cannot end a screen read");

        System.out.println("  ok    quota: one plain line; controls: disabled is marked");
        System.out.println("        " + checks + " checks");
    }
}
