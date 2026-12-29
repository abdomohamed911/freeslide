package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * The path an action takes, as points, so the cursor and the gesture use the same one.
 *
 * The drawing and the touch must not be two descriptions of the same movement: if the cursor animates to
 * one place and the gesture dispatches to another, the animation is a lie. So there is one function per
 * kind of action, the gesture builds its Path from these points, and the cursor animates over the same
 * list.
 *
 * Coordinates are screen pixels, which is what the accessibility tree reports and what a full-screen
 * overlay with layout-in-screen and no insets draws in, so the mapping is the identity by construction.
 * It is written down here, and tested, rather than assumed in two places.
 */
public final class Paths {

    public static final class Pt {
        public final float x;
        public final float y;

        public Pt(float x, float y) {
            this.x = x;
            this.y = y;
        }

        public String toString() {
            return "(" + x + "," + y + ")";
        }
    }

    private Paths() {
    }

    /** A tap is a point. */
    public static List<Pt> tap(float x, float y) {
        List<Pt> out = new ArrayList<>(1);
        out.add(new Pt(x, y));
        return out;
    }

    /** A swipe or a drag is a line from where the finger goes down to where it lifts. */
    public static List<Pt> line(float x1, float y1, float x2, float y2) {
        List<Pt> out = new ArrayList<>(2);
        out.add(new Pt(x1, y1));
        out.add(new Pt(x2, y2));
        return out;
    }

    public static List<Pt> swipe(float x1, float y1, float x2, float y2) {
        return line(x1, y1, x2, y2);
    }

    public static List<Pt> drag(float x1, float y1, float x2, float y2) {
        return line(x1, y1, x2, y2);
    }

    /**
     * Screen pixels for a point the app holds.
     *
     * The accessibility tree and the overlay already share one space: a full-screen overlay laid out in
     * screen coordinates with the insets removed draws where the tree reports. The rotation is handled by
     * Android re-laying the window out, not by turning the numbers here, so this is the identity, written
     * once so both callers can be checked against it.
     */
    public static float[] map(float x, float y, int rotationDegrees) {
        return new float[]{x, y};
    }

    /** How long the cursor takes to travel the path, given the approach time it is allowed. */
    public static long travelMs(List<Pt> points, long approachMs) {
        if (points == null || points.size() < 2) return Math.max(1, approachMs);
        return Math.max(1, approachMs);
    }

    /** The label the cursor shows beside itself while it works. */
    public static String labelFor(String cmd, String what) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(java.util.Locale.ROOT);
        String w = what == null ? "" : what.trim();
        String target = w.isEmpty() ? "the control" : "\"" + (w.length() > 24 ? w.substring(0, 24) + "…" : w) + "\"";
        switch (c) {
            case "press":
            case "tap":
            case "long":
                return "Tapping " + target;
            case "swipe":
                return "Swiping";
            case "drag":
                return "Dragging";
            case "scroll":
                return "Scrolling";
            case "type":
                return "Typing";
            case "enter":
                return "Pressing enter";
            case "open":
                return "Opening";
            case "key":
                return "Key " + (w.isEmpty() ? "" : w).trim();
            case "show":
                return "This one: " + target;
            default:
                return "Working";
        }
    }
}
