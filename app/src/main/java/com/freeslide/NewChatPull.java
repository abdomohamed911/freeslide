package com.freeslide;

/**
 * The drag-up that starts a new chat, as arithmetic rather than as a view.
 *
 * It only arms when the list is already at the bottom and the finger is pulling up. It tracks the
 * distance, disarms when the finger comes back under the threshold, and gives up entirely on a second
 * finger, a rotation or a cancelled event. The view draws the ring from {@link #progress()} and asks
 * {@link #released()} whether the release was a commit.
 *
 * Plain Java, no Android, so the threshold is tested without a phone.
 */
public final class NewChatPull {

    /** The ring starts at this size. */
    public static final float RING_DP = 36f;
    /** Past this distance the pull is a commit. */
    public static final float THRESHOLD_DP = 96f;

    private boolean armed = false;
    private boolean disabled = false;
    private float distanceDp = 0f;
    private int fingers = 1;

    /** A task is running: the pull does nothing, and the drawer and the top bar are how a chat starts. */
    public void disabled(boolean d) {
        disabled = d;
        if (d) reset();
    }

    public boolean disabled() {
        return disabled;
    }

    /**
     * The finger went down. It arms only when the list is at the bottom: a pull that starts in the middle
     * of a long conversation is a scroll, not a new chat.
     */
    public boolean down(boolean listAtBottom) {
        reset();
        if (disabled) return false;
        armed = listAtBottom;
        fingers = 1;
        return armed;
    }

    public boolean armed() {
        return armed;
    }

    /** The finger moved. Returns true when this move crossed the threshold for the first time. */
    public boolean move(float dyDp, int fingerCount) {
        if (!armed) return false;
        if (fingerCount > 1) {
            abort();
            return false;
        }
        fingers = fingerCount;
        boolean wasPast = past();
        // Pulling up is a negative dy in the phone's coordinates; only upward travel counts.
        distanceDp = Math.max(0f, -dyDp);
        return !wasPast && past();
    }

    /** True while the pull is past the threshold. */
    public boolean past() {
        return armed && distanceDp >= THRESHOLD_DP;
    }

    /** 0 to 1 of the way to the threshold, for the ring. */
    public float progress() {
        if (!armed) return 0f;
        float p = distanceDp / THRESHOLD_DP;
        return p < 0f ? 0f : (p > 1f ? 1f : p);
    }

    /** The release. True means a new chat starts; false means everything settles back and nothing happens. */
    public boolean released() {
        boolean commit = past();
        reset();
        return commit;
    }

    /** A rotation, a cancelled event or a second finger: nothing was asked for. */
    public void abort() {
        reset();
    }

    /** True when the pull is still a gesture the view should show. */
    public boolean showing() {
        return armed && distanceDp > 0f;
    }

    private void reset() {
        armed = false;
        distanceDp = 0f;
        fingers = 1;
    }
}
