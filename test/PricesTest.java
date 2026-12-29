import com.freeslide.Prices;

/** Free is an exact id on one endpoint, never a word in a name. */
public class PricesTest {

    static int failed = 0;
    static final String API = "https://generativelanguage.googleapis.com/v1beta/openai";
    static final long NOW = java.time.ZonedDateTime.of(2026, 12, 29, 12, 0, 0, 0, java.time.ZoneOffset.UTC).toInstant().toEpochMilli();

    static void check(String what, boolean ok, String detail) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        } else {
            System.out.println("ok " + what + ": " + detail);
        }
    }

    public static void main(String[] a) {
        // The cap is stored in cents and shown in dollars. Five dollars is 500 cents, and the row must
        // say 5.00, not 50000.00: a control that shows the wrong limit is a control that lies.
        check("a five dollar cap shows as 5.00", Prices.capPerMonth(500).equals("5.00"), Prices.capPerMonth(500));
        check("a fifty cent cap shows as 0.50", Prices.capPerMonth(50).equals("0.50"), Prices.capPerMonth(50));
        check("a cap of zero shows as 0.00", Prices.capPerMonth(0).equals("0.00"), Prices.capPerMonth(0));
        check("a negative cap is shown as zero rather than minus something",
                Prices.capPerMonth(-100).equals("0.00"), Prices.capPerMonth(-100));
        check("twenty dollars shows as 20.00", Prices.capPerMonth(2000).equals("20.00"), Prices.capPerMonth(2000));
        check("one hundred dollars shows as 100.00", Prices.capPerMonth(10_000).equals("100.00"),
                Prices.capPerMonth(10_000));

        // The ids Google's pricing page lists as Free of charge on the Free Tier.
        String[] free = {"gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite",
                "gemini-3.1-flash-lite", "gemini-2.5-flash-lite", "gemini-helium", "gemini-4-hydrogen"};
        for (String id : free) {
            check(id + " is free on the Developer API", Prices.costsNothing(id, API, Prices.Tier.FREE), id);
            check("models/" + id + " is the same id", Prices.costsNothing("models/" + id, API, Prices.Tier.FREE), "prefix stripped");
        }

        // Not free, for one reason each.
        check("a free id on another endpoint is not free",
                !Prices.costsNothing("gemini-3.8-flash", "https://openrouter.ai/api/v1", Prices.Tier.FREE), "openrouter");
        check("a provider-prefixed id is not the free id",
                !Prices.costsNothing("google/gemini-3.8-flash", API, Prices.Tier.FREE), "provider prefix kept");
        check("a paid variant that contains a free id is not free",
                !Prices.costsNothing("gemini-3.8-flash-thinking", API, Prices.Tier.FREE), "suffix");
        check("a paid variant with a prefix is not free",
                !Prices.costsNothing("gemini-3.8-flash-preview", API, Prices.Tier.FREE), "preview is a different id");
        check("a model the page says has no free tier is not free",
                !Prices.costsNothing("gemini-carbon", API, Prices.Tier.FREE), "carbon");
        check("neon is not free either", !Prices.costsNothing("gemini-neon", API, Prices.Tier.FREE), "neon");
        check("an unknown model is not free", !Prices.costsNothing("some-new-model", API, Prices.Tier.FREE), "unknown");
        check("an empty id is not free", !Prices.costsNothing("", API, Prices.Tier.FREE), "empty");
        check("a null id is not free", !Prices.costsNothing(null, API, Prices.Tier.FREE), "null");
        check("a null endpoint is not free", !Prices.costsNothing("gemini-3.8-flash", null, Prices.Tier.FREE), "null endpoint");
        check("the word flash alone buys nothing", !Prices.costsNothing("flash", API, Prices.Tier.FREE), "not an id");

        // Money.
        check("a free model reserves no cents", Prices.costMicroUsd("gemini-3.8-flash", 5000, 0, Prices.Tier.FREE, API, NOW) == 0, "0");
        check("a priced paid model reserves money", Prices.costMicroUsd("gemini-3.8-flash", 1000, 0, Prices.Tier.PAID, API, NOW) > 0,
                "micro " + Prices.costMicroUsd("gemini-3.8-flash", 1000, 0, Prices.Tier.PAID, API, NOW));
        check("a model with no known price is refused rather than guessed",
                Prices.costMicroUsd("gpt-4o", 1000, 0, Prices.Tier.PAID, API, NOW) == -1, "-1");
        check("an unpriced model is not priced()", !Prices.priced("gpt-4o"), "gpt-4o");
        check("a free id is priced()", Prices.priced("gemini-3.8-flash"), "3.8-flash");
        check("a free id on a paid endpoint reserves cents",
                Prices.costMicroUsd("gemini-3.8-flash", 1000, 0, Prices.Tier.FREE, "https://openrouter.ai/api/v1", NOW) > 0, "paid route");
        check("zero tokens cost nothing", Prices.costMicroUsd("gemini-3.8-flash", 0, 0, Prices.Tier.PAID, API, NOW) == 0, "0");
        check("a fraction of a cent is kept, not rounded up to a cent",
                Prices.costMicroUsd("gemini-3.8-flash", 10, 0, Prices.Tier.PAID, API, NOW) > 0
                        && Prices.costMicroUsd("gemini-3.8-flash", 10, 0, Prices.Tier.PAID, API, NOW) < 10_000,
                "micro " + Prices.costMicroUsd("gemini-3.8-flash", 10, 0, Prices.Tier.PAID, API, NOW));
        check("a pro model costs more than a flash one",
                Prices.costMicroUsd("gemini-3.8-flash", 1000, 0, Prices.Tier.PAID, API, NOW) > Prices.costMicroUsd("gemini-3.5-flash-lite", 1000, 0, Prices.Tier.PAID, API, NOW),
                "pro vs flash");

        long dec = java.time.ZonedDateTime.of(2026, 12, 30, 12, 0, 0, 0, java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        long jan = java.time.ZonedDateTime.of(2027, 1, 2, 12, 0, 0, 0, java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        long inDec = Prices.costMicroUsd("gemini-3.8-flash", 1_000_000, 0, Prices.Tier.PAID, API, dec);
        long inJan = Prices.costMicroUsd("gemini-3.8-flash", 1_000_000, 0, Prices.Tier.PAID, API, jan);
        check("3.8 Flash input is 0.75 dollars per million in December 2026", inDec == 750_000, "micro " + inDec);
        check("3.8 Flash input is 1.50 dollars per million from 1 January 2027", inJan == 1_500_000, "micro " + inJan);
        long outDec = Prices.costMicroUsd("gemini-3.8-flash", 0, 1_000_000, Prices.Tier.PAID, API, dec);
        long outJan = Prices.costMicroUsd("gemini-3.8-flash", 0, 1_000_000, Prices.Tier.PAID, API, jan);
        check("3.8 Flash output is 3.75 dollars per million in December 2026", outDec == 3_750_000, "micro " + outDec);
        check("3.8 Flash output is 7.50 dollars per million from 1 January 2027", outJan == 7_500_000, "micro " + outJan);
        check("the declared tier decides, not the model name",
                Prices.costMicroUsd("gemini-3.8-flash", 1_000_000, 0, Prices.Tier.UNKNOWN, API, dec) == 750_000,
                "unknown is priced as paid");
        check("a free-tier id on a paid tier is still charged",
                Prices.costMicroUsd("gemini-helium", 1_000_000, 0, Prices.Tier.PAID, API, dec) == 1_500_000,
                "helium paid");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
