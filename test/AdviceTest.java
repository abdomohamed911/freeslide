import com.freeslide.Advice;
import com.freeslide.Prices;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * What the owner is told when nothing was sent.
 *
 * The failure this guards, from the device report: a fresh install says every model is paid, which is
 * true and useless, and a missing key says the model could not be reached, which no retry will fix. The
 * defaults stay safe; the sentences say which tap fixes it.
 */
public class AdviceTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        ok(Advice.blockedReason(Prices.Tier.UNKNOWN, "the endpoint is wrong").equals(Advice.BILLING),
                "an unknown tier gets the billing sentence, not the endpoint's complaint");
        ok(Advice.blockedReason(null, "x").equals(Advice.BILLING), "no tier at all is the same sentence");
        ok(Advice.blockedReason(Prices.Tier.FREE, "the endpoint is wrong").equals("the endpoint is wrong"),
                "a known tier passes the endpoint's own reason through");
        ok(Advice.blockedReason(Prices.Tier.PAID, "").isEmpty(), "and an empty reason stays empty");
        ok(Advice.BILLING.contains("Billing tier"), "the billing sentence names the setting");
        ok(Advice.BILLING.contains("Free or Paid"), "and the choice");
        ok(Advice.BILLING.startsWith("Nothing was sent."), "and says plainly that nothing was sent");

        ok(Advice.noKey(false, false).equals(Advice.NO_KEY), "no key gets the key sentence");
        ok(Advice.noKey(true, false).isEmpty(), "a key gets no sentence");
        ok(Advice.noKey(false, true).isEmpty(), "the custom provider is not told to use the Gemini key box");
        ok(Advice.NO_KEY.contains("No model key is saved"), "the sentence says what is missing");
        ok(Advice.NO_KEY.contains("then Save"), "and ends with the step that saves it");

        // Both places he named use it, and the hard-coded every-model-is-paid line is gone.
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"), StandardCharsets.UTF_8);
        ok(model.contains("public static String blockedReason()"), "Model has blockedReason()");
        ok(model.contains("Advice.blockedReason("), "and it is the advice class that decides");
        ok(!model.contains("Every model in the chain is a paid one and paid requests are off"),
                "the hard-coded every-model-is-paid sentence is gone from triage");
        ok(model.contains("res.error = blockedReason();"), "send reports the same reason");
        ok(model.contains("res.fatal = true;"), "and a missing key is fatal, so nothing retries it");
        int triage = model.indexOf("public static Ask triage(String text, String facts, String recent)");
        int noKey = model.indexOf("Advice.noKey(", triage);
        ok(noKey > triage && noKey < model.indexOf("List<Msg> msgs", triage),
                "triage checks the key before it builds any prompt");

        // The settings sentences.
        String setup = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupActivity.java"), StandardCharsets.UTF_8);
        ok(setup.contains("The key box is further down; paste it there, then Save"),
                "the key row points to where the box actually is");
        ok(!setup.contains("Paste it in the key box above"), "and no longer points above");
        ok(setup.contains("another device on this network"), "the Wi-Fi hint talks about another device, not another app");
        ok(setup.contains("hyperosTip"), "the HyperOS tip is decided in code");
        String xml = Files.readString(Path.of("app/src/main/res/layout/activity_setup.xml"), StandardCharsets.UTF_8);
        ok(xml.contains("android:id=\"@+id/hyperosTip\""), "and has an id to hide");
        ok(xml.contains("android:visibility=\"gone\""), "and starts hidden, so a Pixel never sees it");
        ok(!xml.contains("android:text=\"Control from another app\""),
                "the heading with nothing under it is gone");

        System.out.println("  ok    advice: billing tier when unknown, the key sentence when there is no key, settings fixed");
        System.out.println("        " + checks + " checks");
    }
}
