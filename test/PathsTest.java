import com.freeslide.Paths;

import java.util.List;

/**
 * The cursor and the gesture use one path.
 *
 * If the drawing and the touch were two descriptions of the same movement, the animation would be a lie
 * whenever they drifted. These checks pin the one function both use, the coordinate space they share, and
 * the labels the cursor shows.
 */
public class PathsTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        List<Paths.Pt> tap = Paths.tap(100, 200);
        check("a tap is one point", tap.size() == 1, "" + tap.size());
        check("a tap is where it was asked for", tap.get(0).x == 100 && tap.get(0).y == 200, tap.get(0).toString());

        List<Paths.Pt> swipe = Paths.swipe(10, 20, 30, 40);
        check("a swipe is a line", swipe.size() == 2, "" + swipe.size());
        check("a swipe starts where the finger goes down", swipe.get(0).x == 10 && swipe.get(0).y == 20,
                swipe.get(0).toString());
        check("a swipe ends where the finger lifts", swipe.get(1).x == 30 && swipe.get(1).y == 40,
                swipe.get(1).toString());

        List<Paths.Pt> drag = Paths.drag(5, 6, 7, 8);
        check("a drag is the same line as a swipe with the same numbers",
                drag.size() == swipe.size() && drag.get(0).x == 5 && drag.get(1).y == 8, drag.toString());

        // The same numbers through the mapping must not move: one space, by construction.
        for (int rot : new int[]{0, 90, 180, 270}) {
            float[] m = Paths.map(123, 456, rot);
            check("the coordinate space is shared at " + rot + " degrees", m[0] == 123 && m[1] == 456,
                    m[0] + "," + m[1]);
        }

        check("the travel time is the approach time for a point",
                Paths.travelMs(tap, 220) == 220, "" + Paths.travelMs(tap, 220));
        check("the travel time is never zero", Paths.travelMs(tap, 0) >= 1, "" + Paths.travelMs(tap, 0));

        check("a press label names the control", Paths.labelFor("press", "Search").contains("Search"),
                Paths.labelFor("press", "Search"));
        check("a long label is cut", Paths.labelFor("press", "a very long control name that goes on").length() < 40,
                Paths.labelFor("press", "a very long control name that goes on"));
        check("a scroll says so", Paths.labelFor("scroll", "").equals("Scrolling"), Paths.labelFor("scroll", ""));
        check("back says which key", Paths.labelFor("key", "back").contains("back"), Paths.labelFor("key", "back"));

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
