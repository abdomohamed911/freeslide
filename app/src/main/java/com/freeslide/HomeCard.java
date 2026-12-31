package com.freeslide;

/**
 * The one question the home card has to ask when a key is saved and nothing has said what kind of
 * Google project it belongs to.
 *
 * With the tier on Unknown every paid request is refused, and the chat's answer sends the owner to
 * Settings to find the switch. On a fresh install the card was busy with screen control, so the tier
 * question was never on the screen at all. The rule lives here, in plain Java, so it is tested without
 * a phone.
 */
public final class HomeCard {

    private HomeCard() {
    }

    /** True when the card has to ask: a key is saved and nothing has said whether the project is Free or Paid. */
    public static boolean askTier(boolean hasKey, Prices.Tier tier) {
        return hasKey && tier == Prices.Tier.UNKNOWN;
    }

    /** The question above the two buttons, and what is at stake if he says nothing. */
    public static String askText() {
        return "Is your key on a Free or a Paid Google project? Nothing that costs money is sent until you say.";
    }
}
