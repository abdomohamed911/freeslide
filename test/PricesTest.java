import com.freeslide.Prices;

/** A paid model is never a zero-cent request, and a free one never reserves money. */
public class PricesTest {

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        } else {
            System.out.println("ok " + what + ": " + detail);
        }
    }

    public static void main(String[] a) {
        check("a shipped model is free", Prices.isFree("gemini-3.5-flash-lite"), "flash-lite");
        check("a namespaced free model is free", Prices.isFree("google/gemini-3.5-flash-lite"), "openrouter shape");
        check("a model with free in its name is free", Prices.isFree("meta/llama:free"), "free suffix");
        check("a paid model is not free", !Prices.isFree("gpt-4o"), "gpt-4o");
        check("an unknown model is treated as paid", !Prices.isFree("some-new-model"), "unknown");
        check("a free model reserves no cents", Prices.centsFor("gemini-3.5-flash-lite", 5000) == 0, "0");
        check("a paid model reserves cents", Prices.centsFor("gpt-4o", 1000) > 0,
                "cents " + Prices.centsFor("gpt-4o", 1000));
        check("a paid model at zero tokens still reserves nothing", Prices.centsFor("gpt-4o", 0) == 0, "0");
        check("a small paid request reserves at least one cent", Prices.centsFor("gpt-4o", 10) >= 1,
                "cents " + Prices.centsFor("gpt-4o", 10));
        check("a pro model costs more than a flash-lite one",
                Prices.centsFor("gemini-pro", 1000) > Prices.centsFor("gemini-flash-lite", 1000),
                "pro " + Prices.centsFor("gemini-pro", 1000) + " vs lite " + Prices.centsFor("gemini-flash-lite", 1000));
        check("an unknown paid model uses the highest default",
                Prices.centsFor("some-new-model", 1000) == 30, "cents " + Prices.centsFor("some-new-model", 1000));

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
