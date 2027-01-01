package com.freeslide;

import java.util.List;

/**
 * Where an action happens on the screen, for the cursor to draw.
 *
 * The cursor only ever drew a path for a tap, a swipe, a drag, a press and a long press. Scroll, type,
 * enter and open drew nothing at all, so on the owner's own screen the run said "scroll down" and the
 * screen showed no pointer anywhere: the one visible sign that the assistant is doing something was
 * missing for half the command set.
 *
 * Two kinds of answer, because they are honestly different:
 *
 * - A path, when the phone will put a finger somewhere: a tap is a point, a swipe is a line, and a
 *   scroll is a line through the middle of the screen in the direction the finger travels.
 * - A mark, when there is no place to point at: opening an app is a jump, and a key press on a keyboard
 *   the tree does not name has no coordinates. A dot in the middle of the screen with the action's own
 *   label says "this is happening now", which is true, without pretending to know a place it does not.
 *
 * A path shorter than MIN_TRAVEL is widened to it, so a scroll of a few pixels is still a movement
 * somebody can see rather than a dot that looks stuck.
 */
public final class Places {

    /** The shortest path the cursor bothers to draw, in screen pixels. */
    public static final int MIN_TRAVEL = 120;

    private Places() {
    }

    /**
     * The points the cursor travels, or null when the action has no place on the screen.
     *
     * @param idCenter the centre of the control the action names, when there is one
     */
    public static List<Paths.Pt> path(String cmd, String text, int[] idCenter, int w, int h) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(java.util.Locale.ROOT);
        int[] nums = numbers(text);
        if (c.equals("tap") && nums.length >= 2) return Paths.tap(nums[0], nums[1]);
        if ((c.equals("swipe") || c.equals("drag")) && nums.length >= 4) {
            return widen(nums[0], nums[1], nums[2], nums[3], w, h);
        }
        if (idCenter != null && idCenter.length >= 2
                && (c.equals("press") || c.equals("long") || c.equals("type") || c.equals("enter"))) {
            return Paths.tap(idCenter[0], idCenter[1]);
        }
        if (c.equals("scroll")) {
            return scroll(text, w, h);
        }
        return null;
    }

    /** True when the action has no path but still deserves a dot, so the screen shows it is working. */
    public static boolean showsMark(String cmd) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(java.util.Locale.ROOT);
        return c.equals("open") || c.equals("key") || c.equals("enter") || c.equals("type")
                || c.equals("show") || c.equals("wait") || c.equals("done");
    }

    /** Where the dot goes when there is no path: the middle of the screen, which is where the eye is. */
    public static int[] markAt(int w, int h) {
        return new int[]{Math.max(1, w / 2), Math.max(1, h / 2)};
    }

    /**
     * A scroll is a finger line through the middle of the screen. Scrolling down moves the content up,
     * so the finger travels up: the line runs from below the middle to above it.
     */
    private static List<Paths.Pt> scroll(String text, int w, int h) {
        String t = text == null ? "" : text.trim().toLowerCase(java.util.Locale.ROOT);
        int cx = Math.max(1, w / 2);
        int cy = Math.max(1, h / 2);
        int reach = Math.max(MIN_TRAVEL / 2, Math.min(h, w) / 4);
        if (t.contains("up")) return Paths.line(cx, cy - reach / 2, cx, cy + reach / 2);
        if (t.contains("left")) return Paths.line(cx + reach / 2, cy, cx - reach / 2, cy);
        if (t.contains("right")) return Paths.line(cx - reach / 2, cy, cx + reach / 2, cy);
        // Down is the default: "scroll", "scroll down", "scroll to the bottom".
        return Paths.line(cx, cy + reach / 2, cx, cy - reach / 2);
    }

    /** A line too short to see is stretched along its own direction, inside the screen. */
    private static List<Paths.Pt> widen(int x1, int y1, int x2, int y2, int w, int h) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len >= MIN_TRAVEL) return Paths.line(x1, y1, x2, y2);
        double ux = len == 0 ? 0 : dx / len;
        double uy = len == 0 ? -1 : dy / len;
        double half = MIN_TRAVEL / 2.0;
        int ax = clamp((int) Math.round((x1 + x2) / 2.0 - ux * half), w);
        int ay = clamp((int) Math.round((y1 + y2) / 2.0 - uy * half), h);
        int bx = clamp((int) Math.round((x1 + x2) / 2.0 + ux * half), w);
        int by = clamp((int) Math.round((y1 + y2) / 2.0 + uy * half), h);
        return Paths.line(ax, ay, bx, by);
    }

    private static int clamp(int v, int limit) {
        if (limit <= 1) return v;
        return Math.max(0, Math.min(limit - 1, v));
    }

    private static int[] numbers(String text) {
        if (text == null) return new int[0];
        String[] parts = text.trim().split("[^0-9-]+");
        int n = 0;
        for (String p : parts) if (!p.isEmpty() && !p.equals("-")) n++;
        int[] out = new int[n];
        int i = 0;
        for (String p : parts) {
            if (p.isEmpty() || p.equals("-")) continue;
            try {
                out[i++] = Integer.parseInt(p);
            } catch (NumberFormatException e) {
                return new int[0];
            }
        }
        return out;
    }
}
