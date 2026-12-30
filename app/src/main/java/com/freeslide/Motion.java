package com.freeslide;

/**
 * How long a movement takes, and what happens when the owner has asked the phone for less movement.
 *
 * The durations are the ones in integers.xml; this holds the same numbers so the rule is testable
 * without a phone. Reduced motion is a property of the phone, not of the app: when the animator scale
 * is zero, every movement is instant and nothing spins, morphs or slides.
 *
 * Plain Java, no Android.
 */
public final class Motion {

    public static final long PRESS = 100;
    public static final long FADE = 180;
    public static final long MOVE = 260;
    public static final long SHEET = 320;

    private Motion() {
    }

    /** True when the phone's animator duration scale is off. */
    public static boolean reduced(float animatorDurationScale) {
        return animatorDurationScale == 0f;
    }

    /**
     * The duration to use. With reduced motion the answer is zero, and the caller swaps state instead of
     * animating it: a label still changes, only the travel goes.
     */
    public static long duration(long ms, boolean reduced) {
        if (ms <= 0) return 0;
        return reduced ? 0 : ms;
    }

    /** How many degrees a spinning ring turns in one tick, given how long the tick took. */
    public static float spinDegrees(float degreesPerSecond, long tickMs, boolean reduced) {
        if (reduced || tickMs <= 0) return 0f;
        return degreesPerSecond * (tickMs / 1000f);
    }
}
