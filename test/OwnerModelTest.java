import com.freeslide.Prices;
import com.freeslide.Routing;

import java.util.List;

/**
 * The model the owner picks in the sheet is the model the run uses.
 *
 * The 1.44.97 round: the tester picked gemini-3.5-flash-lite in the sheet, and the very next run logged "this run is on
 * gemini-3.6-flash, the strongest allowlisted model, instead of the lite one". The run chain put every stronger
 * allowlisted model in front of the lite ones on a free tier, which moved his choice to the back. The strongest is also
 * the model that keeps timing out on the free allowance, so the choice has to lead.
 */
public class OwnerModelTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        List<String> chain = List.of("gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-helium",
                "gemini-4-hydrogen", "gemini-3.1-flash-lite");
        List<String> run = Routing.runChain(chain, Prices.Tier.FREE, "https://example.invalid");
        ok(!run.isEmpty() && run.get(0).equals("gemini-3.5-flash-lite"),
                "the owner's choice is first, not the strongest allowlisted model (" + (run.isEmpty() ? "empty" : run.get(0)) + ")");
        ok(run.size() == chain.size(), "and nothing is dropped from the chain (" + run.size() + ")");
        ok(run.indexOf("gemini-3.6-flash") > 0, "the stronger models are still there, behind his choice");

        List<String> paid = Routing.runChain(chain, Prices.Tier.PAID, "https://example.invalid");
        ok(paid.equals(chain), "on a paid tier the chain is left exactly as it is");

        List<String> onlyLite = List.of("gemini-3.5-flash-lite");
        ok(Routing.runChain(onlyLite, Prices.Tier.FREE, "https://example.invalid").equals(onlyLite),
                "a chain of one is that one");

        System.out.println("  ok    model: the owner's pick leads the run chain");
        System.out.println("        " + checks + " checks");
    }
}
