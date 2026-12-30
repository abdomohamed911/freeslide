import com.freeslide.SpeedSnap;

/** Three stops, a snap on release, a restore on cancel, and a real alternative for a screen reader. */
public class SpeedSnapTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(SpeedSnap.STOPS.length == 3, "there are three stops");
        ok(SpeedSnap.STOPS[0] == 500 && SpeedSnap.STOPS[1] == 220 && SpeedSnap.STOPS[2] == 80,
                "the stops are the real ones: 500, 220, 80");
        ok(SpeedSnap.NAMES[0].equals("Deliberate") && SpeedSnap.NAMES[1].equals("Balanced")
                && SpeedSnap.NAMES[2].equals("Fast"), "and their names");
        ok(SpeedSnap.caption().equals("Changes pointer animation only."), "the caption says what it changes");

        SpeedSnap s = new SpeedSnap(1);
        ok(s.committedMs() == 220, "it starts where it was stored");
        ok(s.committedName().equals("Balanced"), "with that stop's name");

        s.startDrag();
        ok(s.dragging(), "a drag is in progress");
        ok(s.drag(0.1f), "moving towards the slow end changes the preview");
        ok(s.previewMs() == 500, "the preview is the nearest stop");
        ok(s.committedMs() == 220, "and the committed value has not changed yet");
        ok(!s.drag(0.15f), "moving within one stop does not fire again");
        ok(s.release() == 0, "releasing commits the previewed stop");
        ok(s.committedMs() == 500, "and that is what is saved");

        // A cancelled drag restores the old value.
        s.startDrag();
        s.drag(1f);
        ok(s.previewMs() == 80, "the preview moved to the fast stop");
        ok(s.cancel() == 0, "a cancel keeps the committed stop");
        ok(s.committedMs() == 500, "so the value is the one from before the drag");
        ok(!s.dragging(), "and no drag is in progress");

        // A drag that never moves commits what it started on.
        s.startDrag();
        ok(s.release() == 0, "a drag that did not move commits the same stop");
        ok(s.committedMs() == 500, "and nothing changed");

        // The radio alternative.
        ok(s.choose(2) == 2, "choosing a stop by index works");
        ok(s.committedMs() == 80, "and commits it");
        ok(s.choose(9) == 2, "an index that is not a stop changes nothing");

        // Positions and stored values map to the nearest stop.
        ok(SpeedSnap.indexOfNearest(0f) == 0, "position 0 is the slowest");
        ok(SpeedSnap.indexOfNearest(0.5f) == 1, "the middle is the balanced stop");
        ok(SpeedSnap.indexOfNearest(1f) == 2, "position 1 is the fastest");
        ok(SpeedSnap.indexOfNearest(0.9f) == 2, "a position near the fast end is the fast stop");
        ok(SpeedSnap.indexOfNearest(240) == 1, "a stored 240 ms is the balanced stop");
        ok(SpeedSnap.indexOfNearest(60) == 2, "a stored 60 ms is the fast stop");

        // A drag that leaves the track does not go past the ends.
        s.startDrag();
        s.drag(-4f);
        ok(s.previewMs() == 500, "dragging past the slow end stays on the slowest stop");
        s.drag(4f);
        ok(s.previewMs() == 80, "dragging past the fast end stays on the fastest stop");

        System.out.println("SpeedSnapTest ok: " + checks + " checks");
    }
}
