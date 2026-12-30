package com.freeslide;

/**
 * The three-stop action-speed slider, as arithmetic.
 *
 * The stops are the real ones from Speeds: Deliberate 500 ms, Balanced 220 ms, Fast 80 ms. Dragging
 * previews a stop; releasing snaps to the nearest one and commits it; a cancelled drag restores the value
 * the slider had before the drag started. Only a commit is ever saved.
 *
 * Plain Java, no Android.
 */
public final class SpeedSnap {

    /** The three stops, slowest first. */
    public static final int[] STOPS = {500, 220, 80};
    public static final String[] NAMES = {"Deliberate", "Balanced", "Fast"};

    private int committed = 1;
    private int preview = 1;
    private boolean dragging = false;

    public SpeedSnap(int startIndex) {
        committed = indexOfNearest(startIndex >= 0 && startIndex < STOPS.length ? STOPS[startIndex] : STOPS[1]);
        preview = committed;
    }

    public int committedIndex() {
        return committed;
    }

    public int committedMs() {
        return STOPS[committed];
    }

    public String committedName() {
        return NAMES[committed];
    }

    /** The stop the thumb is over right now: the preview while dragging, the committed one otherwise. */
    public int previewIndex() {
        return dragging ? preview : committed;
    }

    public int previewMs() {
        return STOPS[previewIndex()];
    }

    public boolean dragging() {
        return dragging;
    }

    /** A drag started. The committed value is kept so a cancel can restore it. */
    public void startDrag() {
        dragging = true;
        preview = committed;
    }

    /**
     * The drag moved to a position between 0 and 1 of the track, where 0 is the slowest stop and 1 the
     * fastest. Returns true when the previewed stop changed, which is when the haptic is due.
     */
    public boolean drag(float position) {
        if (!dragging) return false;
        int was = preview;
        preview = indexOfNearest(position);
        return preview != was;
    }

    /** The release: the previewed stop becomes the committed one. */
    public int release() {
        if (!dragging) return committed;
        committed = preview;
        dragging = false;
        return committed;
    }

    /** A cancelled drag: the committed value is the one from before, and the thumb goes back to it. */
    public int cancel() {
        dragging = false;
        preview = committed;
        return committed;
    }

    /** The radio-button alternative, for a screen reader: pick a stop by index, with no drag at all. */
    public int choose(int index) {
        if (index < 0 || index >= STOPS.length) return committed;
        committed = index;
        preview = index;
        dragging = false;
        return committed;
    }

    /** The stop nearest a position on the track. */
    public static int indexOfNearest(float position) {
        float p = position < 0f ? 0f : (position > 1f ? 1f : position);
        // Positions are the three stops evenly spaced: 0, 0.5 and 1.
        int nearest = 0;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < STOPS.length; i++) {
            float at = i / (float) (STOPS.length - 1);
            float d = Math.abs(p - at);
            if (d < best) {
                best = d;
                nearest = i;
            }
        }
        return nearest;
    }

    /** The stop nearest a delay in milliseconds, so a stored value can be turned back into a stop. */
    public static int indexOfNearest(int ms) {
        int nearest = 0;
        int best = Integer.MAX_VALUE;
        for (int i = 0; i < STOPS.length; i++) {
            int d = Math.abs(ms - STOPS[i]);
            if (d < best) {
                best = d;
                nearest = i;
            }
        }
        return nearest;
    }

    /** What the caption under the slider says. */
    public static String caption() {
        return "Changes pointer animation only.";
    }
}
