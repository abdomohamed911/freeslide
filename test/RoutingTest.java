import com.freeslide.Routing;
import com.freeslide.Prices;
import java.util.Arrays;
import java.util.List;

/** A paid model at the front of the chain is skipped, not fatal. */
public class RoutingTest {

    static int failed = 0;
    static final String API = "https://generativelanguage.googleapis.com/v1beta/openai";

    static void is(String what, String want, List<String> chain, boolean paidOn) {
        Prices.Tier tier = Prices.Tier.FREE;
        String got = Routing.firstEligible(chain, paidOn, API, tier);
        if (!want.equals(got)) {
            System.out.println("FAIL " + what + ": wanted \"" + want + "\", got \"" + got + "\"");
            failed++;
        } else {
            System.out.println("ok " + what + ": " + got);
        }
    }

    public static void main(String[] a) {
        is("a free first model is used as it is", "gemini-3.8-flash",
                Arrays.asList("gemini-3.8-flash", "gemini-helium"), false);
        is("paid first, then free: the free one runs", "gemini-helium",
                Arrays.asList("gpt-4o", "gemini-helium"), false);
        is("several paid before a free one: the free one runs", "gemini-helium",
                Arrays.asList("gpt-4o", "claude-3", "gemini-helium"), false);
        is("nothing eligible: nothing runs", "", Arrays.asList("gpt-4o", "claude-3"), false);
        is("nothing eligible with an empty chain", "", Arrays.asList(), false);
        is("with paid on, a priced paid model runs", "gemini-3.8-flash",
                Arrays.asList("gemini-3.8-flash", "gemini-helium"), true);
        is("a free model is preferred over a paid one when it comes first", "gemini-3.8-flash",
                Arrays.asList("gemini-3.8-flash", "gpt-4o"), true);

        if (!Routing.allPaid(Arrays.asList("gpt-4o", "claude-3"), false, API, Prices.Tier.FREE)) {
            System.out.println("FAIL a chain of paid models is not reported as all paid");
            failed++;
        } else {
            System.out.println("ok a chain of paid models is reported as all paid");
        }
        if (Routing.allPaid(Arrays.asList("gpt-4o", "gemini-helium"), false, API, Prices.Tier.FREE)) {
            System.out.println("FAIL a chain with a free model was reported as all paid");
            failed++;
        } else {
            System.out.println("ok a chain with a free model is not all paid");
        }
        if (Routing.allPaid(Arrays.asList("gemini-3.8-flash"), true, API, Prices.Tier.PAID)) {
            System.out.println("FAIL a priced model was reported as blocked with paid on");
            failed++;
        } else {
            System.out.println("ok a priced model runs with paid on");
        }
        if (!Routing.allPaid(Arrays.asList("gpt-4o"), true, API, Prices.Tier.PAID)) {
            System.out.println("FAIL an unpriced model was treated as runnable with paid on");
            failed++;
        } else {
            System.out.println("ok an unpriced model is blocked even with paid on");
        }
        if (!Routing.allPaid(Arrays.asList("gemini-helium"), false, API, Prices.Tier.UNKNOWN)) {
            System.out.println("FAIL unknown tier was treated as free");
            failed++;
        } else {
            System.out.println("ok an unknown tier is priced as paid and blocked while paid is off");
        }

        List<String> runnable = Routing.runnable(Arrays.asList("gpt-4o", "gemini-helium", "claude-3"), false, API, Prices.Tier.FREE);
        if (runnable.size() != 1 || !runnable.get(0).equals("gemini-helium")) {
            System.out.println("FAIL the runnable chain is wrong: " + runnable);
            failed++;
        } else {
            System.out.println("ok the runnable chain keeps only what may run");
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
