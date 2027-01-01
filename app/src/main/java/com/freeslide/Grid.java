package com.freeslide;

/**
 * The 0 to 1000 grid, for the one case where there is nothing else to press.
 *
 * A vision proposal normally has to resolve to a named element, which is the safe rule. But a canvas, a game, or a
 * widget picker can present zero nodes at all, and then that rule dead-ends. The grid is the last resort and it is
 * fenced: it is only usable when the element list is empty, never when a resolvable number exists, and the action still
 * carries its written reason and still passes the safety groups unchanged.
 *
 * Plain Java, so the conversion and the fence are tested without a phone.
 */
public final class Grid {

    private Grid() {
    }

    /** The grid is usable only when the screen gave nothing to press by name. */
    public static boolean usable(int elements) {
        return elements <= 0;
    }

    /** A grid point to screen pixels. 0 to 1000 in, the screen's own size out, clamped to the screen. */
    public static int[] toPixels(int gx, int gy, int w, int h) {
        int x = Math.round(Math.max(0, Math.min(1000, gx)) / 1000f * Math.max(1, w));
        int y = Math.round(Math.max(0, Math.min(1000, gy)) / 1000f * Math.max(1, h));
        return new int[]{Math.max(0, Math.min(Math.max(0, w - 1), x)), Math.max(0, Math.min(Math.max(0, h - 1), y))};
    }

    /** The journal line for a grid press: it says what it was, so a coordinate tap is never mistaken for a named one. */
    public static String line(int gx, int gy, int[] px, String reason) {
        String r = reason == null ? "" : reason.trim();
        return "coordinate-fallback: grid " + gx + "," + gy + " -> " + px[0] + "," + px[1]
                + (r.isEmpty() ? " (no reason given)" : " because " + r);
    }

    /** The refusal when the grid is asked for on a screen that does have names to use. */
    public static String notNeeded(int elements) {
        return "hard:this screen lists " + elements + " element(s), so use a number rather than a grid point";
    }
}
