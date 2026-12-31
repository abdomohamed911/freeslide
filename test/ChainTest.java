import com.freeslide.Chain;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Which model the connection test uses.
 *
 * The failure this guards, from the device report: Test connection tried the last model in the chain,
 * which is the most expensive one, and reported that the answer ran out of time while chat worked.
 */
public class ChainTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        List<String> three = Arrays.asList("gemini-2.5-flash-lite", "gemini-3.1-flash-lite", "gemini-4-hydrogen");
        ok(Chain.first(three, "chosen").equals("gemini-2.5-flash-lite"),
                "the first entry of the chain is the one tested, not the last");
        ok(!Chain.first(three, "chosen").equals(three.get(three.size() - 1)),
                "with three entries the first and the last are different, and it is not the last");
        ok(Chain.first(Arrays.asList("  spaced  "), "chosen").equals("spaced"), "a padded name is trimmed");
        ok(Chain.first(null, "chosen").equals("chosen"), "no chain falls back to the chosen model");
        ok(Chain.first(Arrays.asList(), "chosen").equals("chosen"), "an empty chain falls back too");
        ok(Chain.first(Arrays.asList("  "), "chosen").equals("chosen"), "a blank first entry falls back");
        ok(Chain.first(three, null).equals("gemini-2.5-flash-lite"), "a null fallback does not matter when the chain has one");

        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"), StandardCharsets.UTF_8);
        ok(model.contains("Chain.first(set, Prefs.model())"), "the connection test asks this class");
        ok(!model.contains("set.get(set.size() - 1)"), "and no longer takes the last entry");

        // What the ledger settled on, and the line the app shows for it.
        ok(model.contains("describeSettle("), "the settlement basis is described in one place");
        ok(model.contains("on the provider's reported"), "the provider's own token count is named");
        ok(model.contains("on the estimate, because the provider reported no usage"),
                "and so is the estimate, when nothing was reported");
        ok(model.contains("Journal.line(\"credits: settled \""), "and the journal records which one it was");
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"), StandardCharsets.UTF_8);
        ok(main.contains("Model.lastSettle"), "the answer line shows the charge and its basis");
        String credits = Files.readString(Path.of("app/src/main/java/com/freeslide/Credits.java"), StandardCharsets.UTF_8);
        ok(credits.contains("actual == r.credits ? \"as reserved\""), "the ledger records whether the charge matched the estimate");
        ok(credits.contains("s.reservedToday -= r.credits"), "and the difference between reservation and charge is released");

        System.out.println("  ok    chain: the connection test uses the first entry, and the ledger's basis is shown and journalled");
        System.out.println("        " + checks + " checks");
    }
}
