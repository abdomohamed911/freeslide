import com.freeslide.EdgeSwipe;

/**
 * A heads-up notification over the top-left corner swallowed taps on the menu button: an alarm ringing at 6:40
 * covered it and the drawer could not be opened until the alarm was stopped. A swipe from the very left edge did
 * not work either, because Android 16 gives that edge to the system Back gesture. The drawer has to open from the
 * body of the chat, and a vertical scroll has to stay a scroll.
 */
public class EdgeSwipeTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        float min = 168f;
        ok(EdgeSwipe.opensDrawer(200f, 20f, min), "a sideways swipe in the body opens it");
        ok(EdgeSwipe.opensDrawer(400f, 60f, min), "from anywhere in the chat, not just the edge: Android 16 owns the edge");
        ok(!EdgeSwipe.opensDrawer(60f, 0f, min), "a short nudge does not");
        ok(!EdgeSwipe.opensDrawer(200f, 400f, min), "a vertical scroll stays a scroll");
        ok(EdgeSwipe.closesDrawer(-200f, 30f, min), "a swipe left closes it");
        ok(!EdgeSwipe.closesDrawer(200f, 30f, min), "a swipe right does not close it");
        ok(!EdgeSwipe.closesDrawer(-200f, 400f, min), "a vertical drag does not close it");

        System.out.println("EdgeSwipeTest ok: " + checks + " checks");
    }
}
