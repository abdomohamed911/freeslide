import com.freeslide.HomeCard;
import com.freeslide.Prices;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The one-tap tier that was not on the phone.
 *
 * On 31 Dec a fresh install with a key saved and the tier on Unknown showed "Turn on" for screen
 * control and nothing else, and the chat still sent the owner to Settings to find Billing tier. The
 * branch existed and was never on the screen. These checks fail if the question stops being asked on
 * a fresh install, or if the card stops carrying a control for it.
 */
public class HomeCardTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        // The state the phone was in: a key saved, no answer about the project yet.
        ok(HomeCard.askTier(true, Prices.Tier.UNKNOWN), "a key saved with no tier asks the question");
        ok(!HomeCard.askTier(true, Prices.Tier.FREE), "a Free project is not asked again");
        ok(!HomeCard.askTier(true, Prices.Tier.PAID), "a Paid project is not asked again");
        ok(!HomeCard.askTier(false, Prices.Tier.UNKNOWN), "no key yet: the key comes first");
        ok(HomeCard.askText().contains("Free") && HomeCard.askText().contains("Paid"),
                "the question names both answers");
        ok(HomeCard.askText().contains("costs money"), "the question says what saying nothing costs");

        // The question is on the card only if the card has a control for it, wired to the tier.
        String layout = Files.readString(Path.of("app/src/main/res/layout/activity_main.xml"), StandardCharsets.UTF_8);
        ok(layout.contains("id/setupTierFree"), "the card carries a Free button");
        ok(layout.contains("id/setupTierPaid"), "the card carries a Paid button");
        ok(layout.contains("id/setupTier\""), "the card carries the block that holds them");

        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(main.contains("HomeCard.askTier"), "the card asks HomeCard whether to show the question");
        ok(main.contains("setupTierFree"), "the Free button is found on the card");
        ok(main.contains("setupTierPaid"), "the Paid button is found on the card");
        ok(main.contains("setupTier.setVisibility(askTier"), "the block's visibility follows the question");

        System.out.println("HomeCardTest ok: " + checks + " checks");
    }
}
