import com.freeslide.Motion;

/** Reduced motion means instant, and the durations are the ones the tokens name. */
public class MotionTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Motion.PRESS == 100, "press is 100 ms");
        ok(Motion.FADE == 180, "fade is 180 ms");
        ok(Motion.MOVE == 260, "move is 260 ms");
        ok(Motion.SHEET == 320, "sheet is 320 ms");

        ok(Motion.reduced(0f), "a zero animator scale is reduced motion");
        ok(!Motion.reduced(1f), "a normal animator scale is not");
        ok(!Motion.reduced(0.5f), "a halved scale is still motion");

        ok(Motion.duration(Motion.SHEET, false) == 320, "a sheet takes 320 ms normally");
        ok(Motion.duration(Motion.SHEET, true) == 0, "a sheet is instant under reduced motion");
        ok(Motion.duration(0, false) == 0, "a zero duration stays zero");
        ok(Motion.duration(-5, false) == 0, "a negative duration is clamped to zero");

        ok(Motion.spinDegrees(360f, 500, false) == 180f, "half a second of a one-turn ring is half a turn");
        ok(Motion.spinDegrees(360f, 500, true) == 0f, "nothing spins under reduced motion");
        ok(Motion.spinDegrees(360f, 0, false) == 0f, "a tick of no time turns nothing");

        System.out.println("MotionTest ok: " + checks + " checks");
    }
}
