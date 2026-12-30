import com.freeslide.Gestures;

/**
 * Acceptance is not completion, and a late answer cannot undo an ending.
 *
 * These are the cases a phone produces and a boolean loses: a cancelled gesture, a timeout, a callback
 * that arrives after the wait, a gesture invalidated by Stop, and an interrupted one.
 */
public class GesturesTest {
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
        // Accepted is not completed.
        Gestures g = new Gestures();
        check("a new gesture is not verified", !g.verified(), g.word());
        check("the phone accepts it", g.accepted(1000), "refused");
        check("accepted is still not verified", !g.verified(), g.word());
        check("acceptance is not an ending", !g.finished(), g.word());
        check("only the completion callback completes it", g.completed(1500), "refused");
        check("a completed gesture is verified", g.verified(), g.word());
        check("a completed gesture is finished", g.finished(), g.word());

        // Cancelled.
        Gestures c = new Gestures();
        c.accepted(0);
        check("a cancelled gesture ends", c.cancelled(10), "refused");
        check("a cancelled gesture is never verified", !c.verified(), c.word());
        check("a cancelled gesture cannot later complete", !c.completed(20), "allowed");
        check("it stays cancelled", c.state() == Gestures.State.CANCELLED, c.word());

        // Timeout, then a late callback.
        Gestures t = new Gestures();
        t.accepted(0);
        check("a timeout ends the gesture", t.timedOut(3000), "refused");
        check("a timeout is not verified", !t.verified(), t.word());
        check("a late completion after a timeout changes nothing", !t.completed(3001), "allowed");
        check("and it is still a timeout", t.state() == Gestures.State.TIMED_OUT, t.word());

        // Stop during an active gesture.
        Gestures s = new Gestures();
        s.accepted(0);
        s.invalidate();
        check("a stopped gesture is invalidated", s.state() == Gestures.State.INVALIDATED, s.word());
        check("a stopped gesture is never verified", !s.verified(), s.word());
        check("its completion arriving after Stop is ignored", !s.completed(50), "allowed");
        check("and it stays invalidated", s.state() == Gestures.State.INVALIDATED, s.word());

        // Interrupted by another gesture or the phone itself.
        Gestures i = new Gestures();
        i.accepted(0);
        check("an interrupted gesture ends", i.interrupted(5), "refused");
        check("an interrupted gesture is never verified", !i.verified(), i.word());

        // A gesture that was never accepted cannot be completed.
        Gestures n = new Gestures();
        check("a gesture the phone never took cannot complete", !n.completed(1), "allowed");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
