import com.freeslide.Marks;

/** One mark, at the point the gesture used, and never a tick for a failure. */
public class MarksTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Marks.forState("VERIFIED", false) == Marks.Kind.CHECK, "a verified action gets a tick");
        ok(Marks.forState("FAILED", false) == Marks.Kind.CROSS, "a failed action gets a cross");
        ok(Marks.forState("CANCELLED", false) == Marks.Kind.NONE, "a cancelled action gets no mark");
        ok(Marks.forState("PLANNED", false) == Marks.Kind.RIPPLE, "a planned touch ripples");
        ok(Marks.forState("EXECUTING", false) == Marks.Kind.RIPPLE, "an executing touch ripples");
        ok(Marks.forState("EXECUTING", true) == Marks.Kind.RING, "a long press holds a ring");
        ok(Marks.forState(null, false) == Marks.Kind.NONE, "no state, no mark");
        ok(Marks.forState("something else", false) == Marks.Kind.NONE, "an unknown state gets no mark");

        // The two ends never trade places.
        ok(Marks.forState("FAILED", true) != Marks.Kind.CHECK, "a long press that failed is not a tick");
        ok(Marks.forState("VERIFIED", true) == Marks.Kind.CHECK, "a long press that worked is still a tick");

        ok(Marks.isLongPress("long"), "long is a hold");
        ok(Marks.isLongPress("drag"), "a drag is a hold");
        ok(!Marks.isLongPress("press"), "a press is not");
        ok(!Marks.isLongPress("tap"), "a tap is not");
        ok(!Marks.isLongPress(null), "no command is not");

        ok(Marks.openness(0) == 0f, "a ripple starts closed");
        ok(Marks.openness(Marks.RIPPLE_MS) == 1f, "and is open by the end of its window");
        ok(Marks.openness(Marks.RIPPLE_MS / 2) > 0.4f && Marks.openness(Marks.RIPPLE_MS / 2) < 0.6f,
                "half way through it is half open");
        ok(Marks.openness(10_000) == 1f, "it never opens past one");

        ok(Marks.alpha(0) == 1f, "a young mark is fully visible");
        ok(Marks.alpha(Marks.LIFE_MS) == 0f, "and gone once its life is over");
        ok(Marks.alpha(Marks.LIFE_MS + 100) == 0f, "and stays gone");
        ok(Marks.alpha(-1) == 0f, "a mark from the future is not drawn");
        ok(Marks.alpha(Marks.LIFE_MS / 2 - 1) == 1f, "it is still full just before it starts to fade");

        System.out.println("MarksTest ok: " + checks + " checks");
    }
}
