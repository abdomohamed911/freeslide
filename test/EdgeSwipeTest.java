import com.freeslide.EdgeSwipe;

/**
 * A heads-up notification over the top-left corner swallowed taps on the menu button: an alarm ringing at 6:40
 * covered it and the drawer could not be opened until the alarm was stopped. The drawer has to be reachable from
 * the body of the screen, and a scroll that starts near the edge has to stay a scroll.
 */
public class EdgeSwipeTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        float band = 72f;
        float min = 168f;
        ok(EdgeSwipe.opensDrawer(10f, 200f, 20f, band, min), "a swipe from the left edge opens it");
        ok(!EdgeSwipe.opensDrawer(300f, 200f, 20f, band, min), "a swipe from the middle does not");
        ok(!EdgeSwipe.opensDrawer(10f, 60f, 0f, band, min), "a short nudge does not");
        ok(!EdgeSwipe.opensDrawer(10f, 200f, 400f, band, min), "a scroll that starts at the edge stays a scroll");
        ok(EdgeSwipe.closesDrawer(-200f, 30f, min), "a swipe left closes it");
        ok(!EdgeSwipe.closesDrawer(200f, 30f, min), "a swipe right does not close it");
        ok(!EdgeSwipe.closesDrawer(-200f, 400f, min), "a vertical drag does not close it");

        System.out.println("EdgeSwipeTest ok: " + checks + " checks");
    }
}
