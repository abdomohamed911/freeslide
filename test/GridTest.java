/**
 * The grid is the last resort for a screen with no nodes at all, and it is fenced: never when a number could be used.
 */
public class GridTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(com.freeslide.Grid.usable(0), "an empty list may use the grid");
        ok(!com.freeslide.Grid.usable(1), "one named element is enough to make the grid unnecessary");
        ok(!com.freeslide.Grid.usable(40), "a full list never uses the grid");

        int[] p = com.freeslide.Grid.toPixels(500, 500, 1080, 2400);
        ok(p[0] == 540 && p[1] == 1200, "the middle of the grid is the middle of the screen");
        int[] corner = com.freeslide.Grid.toPixels(0, 0, 1080, 2400);
        ok(corner[0] == 0 && corner[1] == 0, "the top left is the top left");
        int[] far = com.freeslide.Grid.toPixels(1000, 1000, 1080, 2400);
        ok(far[0] == 1079 && far[1] == 2399, "the bottom right stays on the screen");
        int[] over = com.freeslide.Grid.toPixels(5000, -20, 1080, 2400);
        ok(over[0] == 1079 && over[1] == 0, "out of range values are clamped, not wrapped");

        String line = com.freeslide.Grid.line(500, 500, p, "the canvas has no controls");
        ok(line.startsWith("coordinate-fallback: grid 500,500 -> 540,1200"), "the line names the grid and the pixels");
        ok(line.contains("because the canvas has no controls"), "the line carries the reason");
        ok(com.freeslide.Grid.line(1, 1, p, "").contains("no reason given"),
                "a grid press with no reason says so rather than passing silently");
        ok(com.freeslide.Grid.notNeeded(12).startsWith("hard:"), "a grid press on a named screen is refused");

        System.out.println("GridTest: " + checks + " checks ok");
    }
}
