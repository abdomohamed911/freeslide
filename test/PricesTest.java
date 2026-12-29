import com.freeslide.Prices;

/** Free is an exact id on one endpoint, never a word in a name. */
public class PricesTest {

    static int failed = 0;
    static final String API = "https://generativelanguage.googleapis.com/v1beta/openai";

    static void check(String what, boolean ok, String detail) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        } else {
            System.out.println("ok " + what + ": " + detail);
        }
    }

    public static void main(String[] a) {
        // The ids Google's pricing page lists as Free of charge on the Free Tier.
        String[] free = {"gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite",
                "gemini-3.1-flash-lite", "gemini-2.5-flash-lite", "gemini-helium", "gemini-4-hydrogen"};
        for (String id : free) {
            check(id + " is free on the Developer API", Prices.isFree(id, API), id);
            check("models/" + id + " is the same id", Prices.isFree("models/" + id, API), "prefix stripped");
        }

        // Not free, for one reason each.
        check("a free id on another endpoint is not free",
                !Prices.isFree("gemini-3.8-flash", "https://openrouter.ai/api/v1"), "openrouter");
        check("a provider-prefixed id is not the free id",
                !Prices.isFree("google/gemini-3.8-flash", API), "provider prefix kept");
        check("a paid variant that contains a free id is not free",
                !Prices.isFree("gemini-3.8-flash-thinking", API), "suffix");
        check("a paid variant with a prefix is not free",
                !Prices.isFree("gemini-3.8-flash-preview", API), "preview is a different id");
        check("a model the page says has no free tier is not free",
                !Prices.isFree("gemini-carbon", API), "carbon");
        check("neon is not free either", !Prices.isFree("gemini-neon", API), "neon");
        check("an unknown model is not free", !Prices.isFree("some-new-model", API), "unknown");
        check("an empty id is not free", !Prices.isFree("", API), "empty");
        check("a null id is not free", !Prices.isFree(null, API), "null");
        check("a null endpoint is not free", !Prices.isFree("gemini-3.8-flash", null), "null endpoint");
        check("the word flash alone buys nothing", !Prices.isFree("flash", API), "not an id");

        // Money.
        check("a free model reserves no cents", Prices.centsFor("gemini-3.8-flash", 5000, API) == 0, "0");
        check("a paid model reserves cents", Prices.centsFor("gpt-4o", 1000, API) > 0,
                "cents " + Prices.centsFor("gpt-4o", 1000, API));
        check("a free id on a paid endpoint reserves cents",
                Prices.centsFor("gemini-3.8-flash", 1000, "https://openrouter.ai/api/v1") > 0, "paid route");
        check("zero tokens reserve nothing", Prices.centsFor("gpt-4o", 0, API) == 0, "0");
        check("a tiny paid request still reserves at least a cent", Prices.centsFor("gpt-4o", 10, API) >= 1,
                "cents " + Prices.centsFor("gpt-4o", 10, API));
        check("a pro model costs more than a flash one",
                Prices.centsFor("gemini-pro", 1000, API) > Prices.centsFor("gemini-flash", 1000, API),
                "pro vs flash");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
