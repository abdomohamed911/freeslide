package com.freeslide;

/**
 * What to tell the owner when nothing was sent, and why.
 *
 * A fresh install starts on an Unknown billing tier, which is priced as paid, so the old message said
 * every model was paid. That is true and useless: the fix is one tap away in Settings and the message
 * now says which tap. A missing key is the same kind of message: it will never resolve by retrying, so
 * it says where the key goes instead.
 *
 * The safe defaults do not move: an Unknown tier still blocks, and a missing key still sends nothing.
 * Only the sentence changes.
 *
 * Plain Java, no Android.
 */
public final class Advice {

    /** Unknown tier: nothing was sent, and the one thing to do is say which project this key is. */
    public static final String BILLING =
            "Nothing was sent. Open Settings, find Billing tier, and say whether your key is Free or Paid.";

    /** No key: retrying cannot help, so the message says where the key goes. */
    public static final String NO_KEY = "No model key is saved. Open Settings, paste your key, then Save.";

    private Advice() {
    }

    /**
     * Why nothing was sent: the tier sentence when the tier is not known, otherwise the routing reason,
     * which is what the endpoint itself says is wrong.
     */
    public static String blockedReason(Prices.Tier tier, String routingReason) {
        if (tier == null || tier == Prices.Tier.UNKNOWN) return BILLING;
        return routingReason == null ? "" : routingReason;
    }

    /**
     * The no-key sentence, or "" when there is a key or when the provider is the custom one, which
     * carries its own key in its own field and is checked elsewhere.
     */
    public static String noKey(boolean hasKey, boolean customProvider) {
        return !hasKey && !customProvider ? NO_KEY : "";
    }
}
