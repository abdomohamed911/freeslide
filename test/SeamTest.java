import com.freeslide.Gestures;

/**
 * The five cases the fake dispatch seam exists for. Each one is a way a touch on a phone ends that a
 * boolean loses: the screen turning, the insets moving, the approach being cancelled before the touch
 * is sent, an answer arriving after the wait, and Stop landing while the gesture runs.
 */
public class SeamTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        rotationMidGesture();
        insetsMidGesture();
        cancelledMidApproach();
        lateCallbackAfterTimeout();
        stopDuringGesture();
        System.out.println("SeamTest ok: " + checks + " checks");
    }

    /** A screen rotation invalidates a gesture in flight: a late completed callback cannot revive it. */
    static void rotationMidGesture() {
        Gestures g = new Gestures();
        ok(g.accepted(1000), "accepted");
        g.invalidate();                                  // the screen turned
        ok(!g.completed(1500), "a completion after a rotation does not count");
        ok(g.state() == Gestures.State.INVALIDATED, "state stays invalidated");
        ok(!g.verified(), "not verified");
        ok(!Gestures.send((gg, ms) -> { throw new AssertionError("sent after a rotation"); }, g, 60),
                "an invalidated gesture is not sent");
    }

    /** A change of insets (keyboard, split screen) invalidates too, and the record stays final. */
    static void insetsMidGesture() {
        Gestures g = new Gestures();
        ok(g.accepted(2000), "accepted");
        g.invalidate();                                  // insets changed under the touch
        ok(!g.cancelled(2100), "a cancellation after invalidation does not rewrite it");
        ok(g.state() == Gestures.State.INVALIDATED, "still invalidated");
        ok(!g.verified(), "not verified");
    }

    /** The approach animation was cancelled before the touch went out: nothing is dispatched. */
    static void cancelledMidApproach() {
        final int[] sent = {0};
        Gestures g = new Gestures();
        g.invalidate();                                  // the cursor was cancelled mid-approach
        boolean r = Gestures.send((gg, ms) -> { sent[0]++; return true; }, g, 60);
        ok(!r, "refused");
        ok(sent[0] == 0, "the dispatcher was never called");
    }

    /** An answer that arrives after the wait is over does not turn a timeout into a success. */
    static void lateCallbackAfterTimeout() {
        Gestures g = new Gestures();
        ok(g.accepted(3000), "accepted");
        ok(g.timedOut(4000), "timed out");
        ok(!g.completed(9000), "a late completion is refused");
        ok(!g.verified(), "not verified");
        ok(g.state() == Gestures.State.TIMED_OUT, "state stays timed out");
    }

    /** Stop during an active gesture reaches the live record and nothing counts afterwards. */
    static void stopDuringGesture() {
        final Gestures g = new Gestures();
        Gestures.live(g);
        boolean ran = Gestures.send((gg, ms) -> {
            ok(gg.accepted(5000), "the phone took it");
            Gestures.invalidateAll();                    // Stop landed while it ran
            ok(!gg.completed(5200), "the completion after Stop does not count");
            return gg.verified();
        }, g, 60);
        ok(!ran, "the gesture does not count as done");
        ok(g.state() == Gestures.State.INVALIDATED, "invalidated by Stop");
        Gestures.clearLive(g);
        ok(!Gestures.send((gg, ms) -> true, g, 60), "nothing is sent after Stop");
    }
}
