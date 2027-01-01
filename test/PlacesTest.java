import com.freeslide.Paths;
import java.util.List;

/**
 * The cursor drew nothing for scroll, type, enter or open: on the owner's screen the run said "scroll
 * down" and no pointer appeared. Half the command set now has a path or a mark.
 */
public class PlacesTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static List<Paths.Pt> p(String cmd, String text, int[] c, int w, int h) {
        return com.freeslide.Places.path(cmd, text, c, w, h);
    }

    public static void main(String[] a) {
        int w = 1080, h = 2400;

        // Tap, swipe and drag keep the coordinates the model gave.
        List<Paths.Pt> tap = p("tap", "540 1200", null, w, h);
        ok(tap != null && tap.size() == 1 && tap.get(0).x == 540 && tap.get(0).y == 1200, "a tap is its point");

        // Scroll has a path now, through the middle, and down means the finger travels up.
        List<Paths.Pt> down = p("scroll", "down", null, w, h);
        ok(down != null && down.size() == 2, "scroll down has a path");
        ok(down.get(0).y > down.get(1).y, "scroll down moves the finger up the screen");
        ok(down.get(0).x == 540, "scroll runs through the middle");
        ok(Math.abs(down.get(0).y - down.get(1).y) >= com.freeslide.Places.MIN_TRAVEL,
                "a scroll is long enough to see");
        List<Paths.Pt> up = p("scroll", "up", null, w, h);
        ok(up.get(0).y < up.get(1).y, "scroll up moves the finger down the screen");
        List<Paths.Pt> right = p("scroll", "right", null, w, h);
        ok(right.get(0).x < right.get(1).x, "scroll right moves the finger right");

        // Type and enter land on the control when the action names one.
        int[] field = {540, 900};
        List<Paths.Pt> type = p("type", "hello", field, w, h);
        ok(type != null && type.get(0).y == 900, "typing points at the field it types into");
        List<Paths.Pt> enter = p("enter", "", field, w, h);
        ok(enter != null && enter.get(0).y == 900, "enter points at the control it is sent to");

        // With no control, open, key, type and enter still show a mark rather than nothing.
        ok(p("open", "com.google.android.deskclock", null, w, h) == null, "opening has no place to point at");
        ok(com.freeslide.Places.showsMark("open"), "opening still shows a dot");
        ok(com.freeslide.Places.showsMark("enter"), "enter still shows a dot");
        ok(com.freeslide.Places.showsMark("type"), "type still shows a dot");
        ok(com.freeslide.Places.showsMark("key"), "a key press still shows a dot");
        int[] mark = com.freeslide.Places.markAt(w, h);
        ok(mark[0] == 540 && mark[1] == 1200, "the dot sits in the middle of the screen");

        // A line too short to see is stretched, and stays on the screen.
        List<Paths.Pt> shortLine = p("swipe", "540 1200 545 1205", null, w, h);
        double dx = shortLine.get(1).x - shortLine.get(0).x;
        double dy = shortLine.get(1).y - shortLine.get(0).y;
        ok(Math.sqrt(dx * dx + dy * dy) >= com.freeslide.Places.MIN_TRAVEL, "a short swipe is widened");
        List<Paths.Pt> edge = p("swipe", "5 5 10 10", null, w, h);
        for (Paths.Pt q : edge) {
            ok(q.x >= 0 && q.x < w && q.y >= 0 && q.y < h, "a widened line stays on the screen");
        }

        // A long line is left exactly as the model gave it.
        List<Paths.Pt> longLine = p("swipe", "100 1800 900 600", null, w, h);
        ok(longLine.get(0).x == 100 && longLine.get(1).x == 900, "a long swipe keeps its own coordinates");

        System.out.println("PlacesTest: " + checks + " checks ok");
    }
}
