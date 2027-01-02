import com.freeslide.Prices;
import com.freeslide.Routing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A run is a plan and a press on a real screen, and the lite model that answers a question well could not find
 * the plus button in Clock. The full flash models are allowlisted on the same free tier, so a run starts on the
 * strongest one and keeps the rest of the chain behind it.
 */
public class RunModelTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static List<String> chain(String... m) {
        return new ArrayList<>(Arrays.asList(m));
    }

    public static void main(String[] a) {
        String google = "https://generativelanguage.googleapis.com/v1beta";
        List<String> c = chain("gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.1-flash-lite");

        List<String> run = Routing.runChain(c, Prices.Tier.FREE, google);
        // The owner's pick leads now. Reordering it behind the stronger models is what made a run say "this run is on
        // gemini-3.6-flash, the strongest allowlisted model, instead of the lite one" a minute after he chose lite, and
        // the strongest is the model that keeps timing out on a free allowance.
        ok(run.get(0).equals("gemini-3.5-flash-lite"), "the model the owner chose leads the run: " + run);
        ok(run.size() == c.size(), "no model is lost: " + run);
        ok(run.indexOf("gemini-3.6-flash") > 0, "the stronger model stays behind it as a fallback: " + run);
        ok(c.get(0).equals("gemini-3.5-flash-lite"), "the owner's own order is not modified in place");

        // Already strong: nothing changes.
        List<String> already = chain("gemini-3.8-flash", "gemini-3.5-flash-lite");
        ok(Routing.runChain(already, Prices.Tier.FREE, google).get(0).equals("gemini-3.8-flash"),
                "a run already on a strong model is left alone");

        // Only lite models: nothing changes.
        List<String> lite = chain("gemini-3.5-flash-lite", "gemini-3.1-flash-lite");
        ok(Routing.runChain(lite, Prices.Tier.FREE, google).equals(lite), "with no strong model the order stands");

        // A paid tier keeps the owner's order: he chose what to spend.
        ok(Routing.runChain(c, Prices.Tier.PAID, google).equals(c), "a paid tier keeps the owner's order");

        // An empty chain is empty, not a crash.
        ok(Routing.runChain(new ArrayList<>(), Prices.Tier.FREE, google).isEmpty(), "an empty chain stays empty");
        ok(Routing.runChain(null, Prices.Tier.FREE, google).isEmpty(), "a null chain is handled");


        // A 503 from the strongest must not send the chain to the weakest: every stronger allowlisted model is
        // tried first, and lite is where it lands when they have all refused.
        List<String> mixed = chain("gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-helium",
                "gemini-3.1-flash-lite", "gemini-4-hydrogen");
        List<String> walked = Routing.runChain(mixed, Prices.Tier.FREE, google);
        ok(walked.indexOf("gemini-3.6-flash") < walked.indexOf("gemini-helium"), "the stronger one comes first");
        ok(walked.indexOf("gemini-helium") < walked.indexOf("gemini-4-hydrogen"), "then the next strongest");
        ok(walked.indexOf("gemini-4-hydrogen") < walked.indexOf("gemini-3.1-flash-lite"),
                "and the other lite model only after every stronger one: " + walked);
        ok(walked.size() == mixed.size(), "nothing is lost by walking by strength");

        System.out.println("RunModelTest ok: " + checks + " checks");
    }
}
