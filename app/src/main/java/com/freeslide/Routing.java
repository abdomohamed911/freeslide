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
