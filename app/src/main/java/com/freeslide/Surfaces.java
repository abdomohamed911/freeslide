package com.freeslide;

/**
 * Whether a surface behind a sheet may be blurred.
 *
 * Blur behind a window arrived in Android 12 (API 31). Below that there is no blur to ask for, so the
 * scrim is solid instead: the same dimming, done with a colour rather than with a blur that would silently
 * do nothing. The decision is a number here so it can be tested rather than assumed.
 *
 * Plain Java, no Android.
 */
public final class Surfaces {

    /** The API level that first has a real window blur. */
    public static final int BLUR_API = 31;

    private Surfaces() {
    }

    public static boolean canBlur(int sdk) {
        return sdk >= BLUR_API;
    }

    /** How opaque the scrim is: solid below 31, a lighter dim above it where the blur does the rest. */
    public static int scrimAlpha(int sdk) {
        return canBlur(sdk) ? 0xC0 : 0xFF;
    }
}
