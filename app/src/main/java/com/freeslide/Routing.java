package com.freeslide;

import java.util.List;

/**
 * Which model in the chain may run, when paid requests are off.
 *
 * A paid model at the front of the chain is skipped, not fatal: the request moves to the next model
 * that may run, which is what stops one paid entry from ending a chat answer. Only when nothing may run
 * does it stop, and then it says why in one sentence rather than a generic failure.
 *
 * Plain Java, so the three cases he named can be tested: paid first then free, several paid before a
 * free one, and none eligible.
 */
public final class Routing {

    /**
     * The chain a run on the phone uses: the strongest allowlisted model first.
     *
     * A run is a plan and a press on a real screen, and the lite model that answers a question well could not
     * find a plus button. The full flash models are allowlisted on the same free tier, so a run starts on one of
     * them and keeps the rest of the chain behind it. The order is not changed for a paid tier, where the owner
     * chose what to spend.
     */
    public static java.util.List<String> runChain(java.util.List<String> chain, Prices.Tier tier, String endpoint) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (chain == null || chain.isEmpty()) return out;
        if (tier != Prices.Tier.FREE) return new java.util.ArrayList<>(chain);
        // The first entry is the model the owner chose in the sheet, and it stays first. Reordering it behind the
        // stronger ones is what made a run say "this run is on gemini-3.6-flash, the strongest allowlisted model,
        // instead of the lite one" a minute after he picked the lite one, and the strongest is the model that keeps
        // timing out on a free allowance. Only the rest of the chain is ordered.
        String chosen = "";
        for (String m : chain) {
            if (m == null || m.trim().isEmpty()) continue;
            chosen = m.trim();
            break;
        }
        java.util.List<String> strong = new java.util.ArrayList<>();
        java.util.List<String> lite = new java.util.ArrayList<>();
        for (String m : chain) {
            if (m == null || m.trim().isEmpty()) continue;
            String id = m.trim();
            if (id.equals(chosen)) continue;
            if (Prices.costsNothing(id, endpoint, tier) && !id.contains("lite")) strong.add(id);
            else lite.add(id);
        }
        if (strong.isEmpty()) return new java.util.ArrayList<>(chain);
        // Every stronger allowlisted model is tried before any lite one. A 503 from the strongest is not a
        // reason to drop to the weakest: the picker holds several allowlisted models and the next strongest
        // is untried. Lite is where the chain lands when they have all refused.
        if (!chosen.isEmpty()) out.add(chosen);
        out.addAll(strong);
        out.addAll(lite);
        return out;
    }

    public static boolean eligible(String model, boolean paidOn, String endpoint, Prices.Tier tier) {
        if (model == null || model.trim().isEmpty()) return false;
        if (Prices.costsNothing(model, endpoint, tier)) return true;
        // Anything else may run only when paid is on and the app knows what it costs.
        return paidOn && Prices.priced(model);
    }

    /** The first model that may run, or "" when none may. */
    public static String firstEligible(List<String> wanted, boolean paidOn, String endpoint, Prices.Tier tier) {
        if (wanted == null) return "";
        for (String m : wanted) if (eligible(m, paidOn, endpoint, tier)) return m;
        return "";
    }

    /** The chain filtered to what may run, in order. */
    public static java.util.List<String> runnable(List<String> wanted, boolean paidOn, String endpoint, Prices.Tier tier) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (wanted == null) return out;
        for (String m : wanted) if (eligible(m, paidOn, endpoint, tier)) out.add(m);
        return out;
    }

    /** True when every model in the list is paid and paid is off, which is the only "nothing runs" case. */
    public static boolean allPaid(List<String> wanted, boolean paidOn, String endpoint, Prices.Tier tier) {
        if (wanted == null || wanted.isEmpty()) return false;
        for (String m : wanted) if (eligible(m, paidOn, endpoint, tier)) return false;
        return true;
    }

    /** What to say when nothing may run. */
    public static String reason(String endpoint) {
        return "every model in the chain is a paid one and paid requests are off, so nothing was sent."
                + " Turn paid on in settings, or add a free model."
                ;
    }

    private Routing() {
    }
}
