package com.freeslide;

/**
 * A swipe from the left edge opens the drawer.
 *
 * The menu button is in the top-left corner, and a heads-up notification from any app sits over that corner:
 * when a Clock alarm rang, the card covered the button and the drawer could not be opened until the alarm was
 * stopped, so the log could not be read. A gesture in the body of the screen is reachable whatever is drawn on
 * top of the bar.
 *
 * Plain Java, no Android: the arithmetic is what is worth testing.
 */
public final class EdgeSwipe {

    private EdgeSwipe() {
    }

    /**
     * True when a gesture that began inside the left edge band has gone far enough right to open the drawer.
     *
     * It has to be mostly sideways, so a vertical scroll that starts near the edge stays a scroll.
     */
    public static boolean opensDrawer(float startX, float dx, float dy, float bandPx, float minDxPx) {
        if (startX > bandPx) return false;
        if (dx < minDxPx) return false;
        return Math.abs(dy) <= dx;
    }

    /** True when a gesture has gone far enough left, and sideways, to close an open drawer. */
    public static boolean closesDrawer(float dx, float dy, float minDxPx) {
        return dx <= -minDxPx && Math.abs(dy) <= -dx;
    }
}
