package com.freeslide;

/**
 * How much the picture moved, as a number.
 *
 * The fingerprint says the element list changed. It cannot see a spinner, a video or a canvas, because none of them
 * changes a node. A cheap mean-absolute difference over a 64 pixel grey thumbnail is enough to tell "the screen is
 * moving" from "the screen is still", and it is used only as a signal: a frame is sent when the pixels moved but the
 * fingerprint did not, and it is never a proof that an action worked.
 *
 * Plain Java: the arithmetic is tested on synthetic arrays.
 */
public final class Pixels {

    private Pixels() {
    }

    /** How many grey samples one thumbnail holds. */
    public static final int SAMPLES = 64;

    /** True when these two thumbnails are comparable at all. */
    public static boolean comparable(byte[] a, byte[] b) {
        return a != null && b != null && a.length == SAMPLES && b.length == SAMPLES;
    }

    /** The mean absolute difference as a percentage of full range, 0 to 100, or -1 when not comparable. */
    public static int diffPct(byte[] a, byte[] b) {
        if (!comparable(a, b)) return -1;
        long sum = 0;
        for (int i = 0; i < SAMPLES; i++) {
            sum += Math.abs((a[i] & 0xFF) - (b[i] & 0xFF));
        }
        return (int) Math.round(sum * 100.0 / (SAMPLES * 255.0));
    }

    /** True when the difference is worth a fresh frame. */
    public static boolean moved(int diffPct) {
        return diffPct >= 3;
    }
}
