import com.freeslide.Credits;
import com.freeslide.Prices;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The card said "allowlisted models cost nothing" next to a balance that fell from 1000 to 892 on free-tier
 * answers, and a call that failed charged 2 credits on an estimate. Both are money said wrongly, so both are
 * pinned here.
 */
public class MoneyWordsTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String free = Prices.tierLine(Prices.Tier.FREE);
        ok(free.contains("cost no money"), "the free card says no money, not free of charge: " + free);
        ok(!free.contains("cost nothing"), "the phrase that contradicted the balance is gone");
        ok(free.contains("daily allowance"), "the card says what credits are");
        ok(free.contains("spent per answer"), "the card says when they are spent");
        ok(Prices.tierLine(Prices.Tier.PAID).contains("every model is charged"), "the paid card is unchanged");
        ok(Prices.tierLine(Prices.Tier.UNKNOWN).contains("paid requests are off"), "the unknown card is unchanged");

        // A turn the owner did not get costs nothing.
        ok(!Credits.chargeable(false, "anything"), "a failed call is not chargeable");
        ok(!Credits.chargeable(true, ""), "an empty answer is not chargeable");
        ok(!Credits.chargeable(true, null), "no answer at all is not chargeable");
        ok(Credits.chargeable(true, "an answer"), "a real answer is chargeable");

        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"),
                StandardCharsets.UTF_8);
        ok(model.contains("Credits.chargeable(a.ok, a.text)"), "the call path asks whether the turn may be charged");
        ok(model.contains("because the call did not go through"), "the ledger says zero in words");
        ok(model.contains("ledger.refund(reqId"), "a failed turn refunds its reservation");

        String setup = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupActivity.java"),
                StandardCharsets.UTF_8);
        ok(setup.contains("Prices.tierLine(tier)"), "the card takes its words from the one place that owns them");

        System.out.println("MoneyWordsTest ok: " + checks + " checks");
    }
}
