package com.freeslide;

/**
 * What a request costs, and whether it costs anything at all.
 *
 * Two facts decide the price and the app only knows one of them itself:
 *
 * 1. The model id and the endpoint. Free is an exact id on Google's Gemini Developer API endpoint, never
 *    a word in a name.
 * 2. Whether the owner's Google Cloud project has billing linked. Under Google's terms a project with a
 *    billing account is a Paid Service whatever the Free Tier price says, and the app cannot see it. So
 *    the owner declares it: FREE, PAID or UNKNOWN. Unknown is the default, and unknown is priced as paid
 *    and refused while paid requests are off.
 *
 * Prices are per million tokens, input and output separately, with the dates they take effect, taken
 * from Google's pricing page on 29 December 2026:
 *
 *   gemini-3.8-flash     in 0.75 -> 1.50, out 3.75 -> 7.50   (changes 1 January 2027)
 *   gemini-3.6-flash     in 0.75 -> 1.50, out 3.75 -> 7.50   (changes 1 January 2027)
 *   gemini-3.5-flash-lite in 0.30, out 2.50
 *   gemini-3.1-flash-lite in 0.25, out 1.50
 *   gemini-2.5-flash-lite in 0.10, out 0.40
 *   gemini-helium        in 1.50, out 7.50
 *   gemini-4-hydrogen    in 1.50, out 7.50
 *
 * Money is kept in micro-dollars (one millionth of a dollar), so a fraction of a cent is carried
 * instead of being rounded up to a whole cent on every request.
 */
public final class Prices {

    /** What the owner says about his Google project. The app never guesses it. */
    public enum Tier { FREE, PAID, UNKNOWN }

    /** One price row: an id, input and output micro-dollars per 1000 tokens, and the day it starts. */
    private static final class Rate {
        final String id;
        final long inMicroPer1k;
        final long outMicroPer1k;
        final String from;

        Rate(String id, long in, long out, String from) {
            this.id = id;
            this.inMicroPer1k = in;
            this.outMicroPer1k = out;
            this.from = from;
        }
    }

    /** The ids Google's pricing page lists as Free of charge on the Free Tier. */
    private static final String[] FREE_IDS = {
            "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite",
            "gemini-2.5-flash-lite", "gemini-helium", "gemini-4-hydrogen"
    };

    /** Paid rates in micro-dollars per 1000 tokens, earliest first. */
    private static final Rate[] RATES = {
            new Rate("gemini-3.8-flash", 750, 3750, "2000-01-01"),
            new Rate("gemini-3.8-flash", 1500, 7500, "2027-01-01"),
            new Rate("gemini-3.6-flash", 750, 3750, "2000-01-01"),
            new Rate("gemini-3.6-flash", 1500, 7500, "2027-01-01"),
            new Rate("gemini-3.5-flash-lite", 300, 2500, "2000-01-01"),
            new Rate("gemini-3.1-flash-lite", 250, 1500, "2000-01-01"),
            new Rate("gemini-2.5-flash-lite", 100, 400, "2000-01-01"),
            new Rate("gemini-helium", 1500, 7500, "2000-01-01"),
            new Rate("gemini-4-hydrogen", 1500, 7500, "2000-01-01"),
    };

    /** The bare model id: "models/gemini-3.8-flash" becomes "gemini-3.8-flash". Nothing else changes. */
    public static String exactId(String model) {
        if (model == null) return "";
        String m = model.trim();
        if (m.startsWith("models/")) m = m.substring("models/".length());
        return m;
    }

    public static boolean isFreeId(String model) {
        String id = exactId(model);
        for (String f : FREE_IDS) if (f.equals(id)) return true;
        return false;
    }

    /**
     * What the billing card says about the tier.
     *
     * The card used to read "allowlisted models cost nothing" next to a balance that fell with every
     * answer: two statements that cannot both be true. The allowance is real and is spent per answer on
     * every model, so the words say that instead of calling a charged answer free.
     */
    public static String tierLine(Tier tier) {
        if (tier == Tier.FREE) {
            return "Free: allowlisted models cost no money. Credits are this phone's daily allowance, spent per answer";
        }
        if (tier == Tier.PAID) {
            return "Paid: every model is charged, and the monthly cap applies";
        }
        return "Unknown: priced as paid, and paid requests are off until you say otherwise";
    }

    /** True only when the tier is declared Free, the id is an allowlisted one, and the endpoint is Google's. */
    public static boolean costsNothing(String model, String endpoint, Tier tier) {
        if (tier != Tier.FREE) return false;
        if (!Endpoints.isGoogleDeveloperApi(endpoint)) return false;
        return isFreeId(model);
    }

    /** The day a rate takes effect is the day it applies from, in UTC. */
    private static String dayOf(long nowMs) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f.format(new java.util.Date(nowMs));
    }

    /** The rate in force for this id today, or null when the app has no price for it. */
    static Rate rateFor(String model, long nowMs) {
        String id = exactId(model);
        String day = dayOf(nowMs);
        Rate best = null;
        for (Rate r : RATES) {
            if (!r.id.equals(id)) continue;
            if (r.from.compareTo(day) <= 0) {
                if (best == null || r.from.compareTo(best.from) > 0) best = r;
            }
        }
        return best;
    }

    public static boolean priced(String model) {
        return rateFor(model, System.currentTimeMillis()) != null;
    }

    /**
     * What this request costs in micro-dollars, or -1 when the app has no price for the model.
     *
     * A free request is 0. A paid one is input tokens at the input rate plus output tokens at the output
     * rate, accumulated in micro-dollars so a fraction of a cent survives.
     */
    public static long costMicroUsd(String model, int inTokens, int outTokens, Tier tier, String endpoint, long nowMs) {
        if (costsNothing(model, endpoint, tier)) return 0;
        Rate r = rateFor(model, nowMs);
        if (r == null) return -1;
        long in = Math.max(0, inTokens);
        long out = Math.max(0, outTokens);
        return (in * r.inMicroPer1k + out * r.outMicroPer1k) / 1000L;
    }

    /**
     * Voice is allowed only when the owner has declared the project Free.
     *
     * Live sessions are charged by the minute on the paid tier, and this phase has no way to reconcile
     * that, so anything other than a declared Free project is refused. Unknown is not free.
     */
    public static boolean liveAllowed(Tier tier) {
        return tier == Tier.FREE;
    }

    /** The dollars-and-cents words for an amount in micro-dollars. */
    /**
     * The paid cap as the settings row says it: cents in, dollars and cents out.
     *
     * The cap is stored in cents and every other money figure in this app is micro-dollars, so the
     * conversion happens once, here, where it can be read and tested. The row did the multiplication
     * inline, which is how a five dollar cap quietly becomes fifty thousand.
     */
    public static String capPerMonth(int cents) {
        return dollars(Math.max(0, cents) * 10_000L);
    }

    public static String dollars(long microUsd) {
        long cents = microUsd / 10_000L;
        return (cents / 100) + "." + String.format(java.util.Locale.US, "%02d", cents % 100);
    }

    private Prices() {
    }
}
