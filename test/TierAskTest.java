import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A fresh install has no billing tier, so nothing is sent and the reply pointed at Settings. On the owner's phone
 * that reads as "I asked something and nothing happened". The question now sits in the chat, as two buttons, and the
 * request carries on from the tap.
 */
public class TierAskTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(main.contains("askTier(chatId, t)"), "a question with no tier asks it in the chat");
        ok(main.contains("Prefs.billingTier() == Prices.Tier.UNKNOWN"), "only an unknown tier is asked about");
        ok(main.contains("My key is Free") && main.contains("My key is Paid"), "the two answers are one tap each");
        ok(main.contains("Prefs.setBillingTier(Prices.Tier.FREE)"), "the free answer is saved");
        ok(main.contains("Prefs.setBillingTier(Prices.Tier.PAID)"), "the paid answer is saved");
        ok(main.contains("think(chatId, pending)"), "the request he made carries on after the tap");
        // The safe default does not move: an unknown tier still sends nothing before the tap.
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"),
                StandardCharsets.UTF_8);
        ok(model.contains("Advice.blockedReason"), "the model path still refuses an unknown tier");
        ok(com.freeslide.Advice.blockedReason(com.freeslide.Prices.Tier.UNKNOWN, "").contains("Billing tier"),
                "the sentence behind the chat question still exists for the paths that cannot ask");
        System.out.println("TierAskTest: " + checks + " checks ok");
    }
}
