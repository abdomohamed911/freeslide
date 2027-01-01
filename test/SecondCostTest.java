import com.freeslide.SecondCost;

/**
 * The second opinion never ran on a fresh balance: Decider forced Math.max(1L, cost), so a free model was asked for
 * as if it cost money and the ledger refused it. Every run then carried on unverified.
 */
public class SecondCostTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(SecondCost.microUsd(0) == 0, "a free model reserves nothing, not one micro-dollar");
        ok(SecondCost.microUsd(250) == 250, "a priced model reserves its price");
        ok(SecondCost.microUsd(-1) < 0, "an unknown price is a refusal, not a guess");
        ok(SecondCost.microUsd(0) < 1, "and nothing is forced up to a minimum");

        System.out.println("SecondCostTest ok: " + checks + " checks");
    }
}
