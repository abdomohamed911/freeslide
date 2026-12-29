import com.freeslide.Defaults;
import com.freeslide.Prices;

/** No default model may make an ordinary chat answer get refused. */
public class DefaultsTest {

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
        check("the default task model is free", Prices.costsNothing(Defaults.MODEL, API, Prices.Tier.FREE), Defaults.MODEL);
        check("the default answer model is free", Prices.costsNothing(Defaults.ANSWER_MODEL, API, Prices.Tier.FREE), Defaults.ANSWER_MODEL);
        check("the default answer model is the one he named", "gemini-3.8-flash".equals(Defaults.ANSWER_MODEL),
                Defaults.ANSWER_MODEL);
        int n = 0;
        for (String m : Defaults.CHAIN) {
            n++;
            check("chain model " + m + " is free", Prices.costsNothing(m, API, Prices.Tier.FREE), m);
        }
        check("the chain is not empty", n > 0, n + " models");
        check("the default task model is the first of the chain",
                Defaults.CHAIN.length > 0 && Defaults.CHAIN[0].equals(Defaults.MODEL), Defaults.CHAIN[0]);

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
