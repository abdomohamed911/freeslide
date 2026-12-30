package com.freeslide;

/**
 * The two rules the voice screen needs that are not drawing and not the socket: what a level becomes,
 * and what state the call is in after an interrupt.
 *
 * Both are pure, so both are tested without a phone. The level is smoothed the same way a meter is: it
 * rises at once and falls gently, so the pulse follows a word instead of flickering at every buffer.
 * The interrupt is not a guess: it ends the current turn, and the state it lands in is the listening one,
 * because that is what the call really does next.
 *
 * Plain Java, no Android.
 */
public final class VoiceFlow {

    /** How fast the meter falls when the sound stops: 8% of the gap per update. */
    public static final float FALL = 0.08f;

    private VoiceFlow() {
    }

    /**
     * The level to draw, from the raw RMS of the buffer just read or just played.
     *
     * A raw RMS of 16-bit audio is small: speech sits around 0.02 to 0.2 of full scale. It is scaled up
     * so the orb moves across its whole range, and clamped so a loud click cannot peg it.
     */
    public static float fromRms(double rms, float previous) {
        float raw = (float) Math.abs(rms) * 8f;
        if (raw > 1f) raw = 1f;
        if (raw < 0f) raw = 0f;
        if (raw >= previous) return raw;
        float next = previous - (previous - raw) * FALL;
        return next < 0f ? 0f : next;
    }

    /**
     * The state after the owner interrupts: the turn is over and the call is listening again. Any other
     * state is left exactly as it was, because an interrupt only means something while something is
     * happening.
     */
    public static String afterInterrupt(String state) {
        String s = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
        switch (s) {
            case "LISTENING":
            case "WORKING":
            case "READY":
                return "LISTENING";
            default:
                return s.isEmpty() ? "ERROR" : s;
        }
    }

    /** True when an interrupt does something in this state. */
    public static boolean interruptible(String state) {
        String s = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
        return s.equals("LISTENING") || s.equals("WORKING") || s.equals("READY");
    }
}
