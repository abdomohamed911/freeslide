import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Declaring Paid while paid requests are switched off must say so. The tier is his, the switch is his, and the app must
 * not silently answer nothing, nor turn one into the other.
 */
public class TierPaidOffTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        int at = main.indexOf("Prefs.setBillingTier(Prices.Tier.PAID)");
        ok(at > 0, "the paid answer is recorded");
        String after = main.substring(at, Math.min(main.length(), at + 900));
        ok(after.contains("Prefs.paidEnabled()"), "the switch is read before saying anything");
        ok(after.contains("Paid requests are switched off in Settings"),
                "the owner is told the switch is off rather than getting silence");
        ok(after.contains("models will run until you turn that on"), "he is told what will happen");
        ok(after.contains("Nothing about your credits or limits has changed"),
                "and that nothing about money moved");
        // It never turns the switch on for him.
        ok(!after.contains("setPaidEnabled(true)"), "the app does not switch paid requests on by itself");
        System.out.println("TierPaidOffTest: " + checks + " checks ok");
    }
}
