import com.freeslide.Evidence;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * The evidence line points at the row that answered.
 *
 * The failure this guards, from the keyed device run: "open Settings and tell me the Android version"
 * answered 16 correctly, and the report's "On screen:" line quoted the IMEI row, because that is what
 * changed on the page.
 */
public class EvidenceTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        List<String> rows = Arrays.asList(
                "12 [TextView] \"IMEI\"",
                "13 [TextView] \"356789012345678\"",
                "14 [TextView] \"Android version\"",
                "15 [TextView] \"16\"");
        String change = "new on screen: IMEI, 356789012345678, Android version";
        ok(Evidence.pick("The Android version is 16.", rows, change).equals("Android version"),
                "the row that answered is the evidence, not the first row that changed");
        ok(!Evidence.pick("The Android version is 16.", rows, change).equals("IMEI"),
                "the IMEI row does not claim an answer about the version");
        ok(Evidence.pick("16", rows, change).equals(change),
                "a one-character answer does not match a row, so the change stands");
        ok(Evidence.pick("The phone is a Pixel 6a.", rows, change).equals(change),
                "an answer no row supports keeps the change as evidence");
        ok(Evidence.pick("", rows, change).equals(change), "no answer keeps the change");
        ok(Evidence.pick("Android version", null, change).equals(change), "no labels keeps the change");
        ok(Evidence.pick("Android version 16 is shown", rows, change).equals("Android version"),
                "the longest matching row wins over a shorter one that also matches");
        ok(Evidence.pick("the version is 356789012345678", rows, change).equals("356789012345678"),
                "a long number that did answer is allowed to be the evidence");
        ok(Evidence.quoted("3 [Button] \"Save\"").equals("Save"), "the quoted words are read off the line");
        ok(Evidence.quoted("3 [Button] Save").isEmpty(), "a line with no quotes has none");

        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"), StandardCharsets.UTF_8);
        ok(runner.contains("Evidence.pick(said, now, \"\")"),
                "the runner asks for the row that answered on the screen it ended on, not the change from a step in the middle");
        ok(runner.contains("Evidence.onScreen(now)"),
                "and falls back to the rows that are on the screen now");

        System.out.println("  ok    evidence: the row that answered is quoted, not the first row that changed");
        System.out.println("        " + checks + " checks");
    }
}
