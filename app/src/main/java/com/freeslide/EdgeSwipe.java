package com.freeslide;

/**
 * A sideways swipe in the chat opens the drawer.
 *
 * The menu button is in the top-left corner, and a heads-up notification from any app sits over that corner:
 * when a Clock alarm rang, the card covered the button and the drawer could not be opened until the alarm was
 * stopped, so the log could not be read.
 *
 * It cannot start at the left edge: on Android 16 that edge belongs to the system's Back gesture, so a swipe
 * beginning there never reaches the app. Three swipes from x=2 to 400, 700 and 800 moved nothing. The drawer
 * opens from anywhere in the body of the chat instead.
 *
 * Plain Java, no Android: the arithmetic is what is worth testing.
 */
public final class EdgeSwipe {

    private EdgeSwipe() {
    }

    /**
     * True when a gesture has gone far enough right to open the drawer.
     *
     * It has to be mostly sideways, so a vertical scroll stays a scroll, and long enough that a nudge on a
     * message is not a gesture.
     */
    public static boolean opensDrawer(float dx, float dy, float minDxPx) {
        if (dx < minDxPx) return false;
        return Math.abs(dy) <= dx;
    }

    /** True when a gesture has gone far enough left, and sideways, to close an open drawer. */
    public static boolean closesDrawer(float dx, float dy, float minDxPx) {
        return dx <= -minDxPx && Math.abs(dy) <= -dx;
    }
}
