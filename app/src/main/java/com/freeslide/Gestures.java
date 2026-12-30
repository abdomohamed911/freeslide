package com.freeslide;

/**
 * The life of one gesture, from the moment the phone accepts it to the moment it is known to have run.
 *
 * A gesture has more endings than a boolean: the phone may accept it and never call back, accept it and
 * cancel it, accept it and answer after the wait is over, or answer for a plan that no longer exists. Only
 * the completion callback means the gesture completed, and even that does not prove the screen changed.
 *
 * So the record is explicit, and every ending is named. A late callback cannot turn an invalidated
 * gesture into a success, because the record is already finished and finished is final.
 *
 * Plain Java, so the endings are tested without a phone.
 */
public final class Gestures {

    /** How a gesture reaches the phone. The real one dispatches; a test answers. */
    public interface Dispatch {
        boolean run(Gestures g, long ms);
    }

    private static volatile Dispatch dispatch = null;

    /** Test seam. Null puts the real dispatcher back. */
    public static void setDispatch(Dispatch d) {
        dispatch = d;
    }

    private static volatile Gestures live = null;

    /** The gesture in flight, so Stop, Pause and a takeover can reach it. */
    public static void live(Gestures g) {
        live = g;
    }

    public static void clearLive(Gestures g) {
        if (live == g) live = null;
    }

    /** Nothing in flight may count any more. */
    public static void invalidateAll() {
        Gestures g = live;
        if (g != null) g.invalidate();
    }

    /**
     * Send it through the seam. A gesture invalidated before it is sent is never sent: the plan that
     * asked for it is gone, so the touch would land for nobody.
     */
    public static boolean send(Dispatch real, Gestures g, long ms) {
        if (g == null || g.finished()) return false;
        Dispatch d = dispatch;
        return d != null ? d.run(g, ms) : real.run(g, ms);
    }

    public enum State { CREATED, ACCEPTED, COMPLETED, CANCELLED, TIMED_OUT, INTERRUPTED, INVALIDATED }

    private State state = State.CREATED;
    private long acceptedAtMs = 0;
    private long finishedAtMs = 0;

    /** The phone took the gesture. That is acceptance, and nothing more. */
    public synchronized boolean accepted(long nowMs) {
        if (state != State.CREATED) return false;
        state = State.ACCEPTED;
        acceptedAtMs = nowMs;
        return true;
    }

    /** The phone says it ran to the end. The only ending that counts as completed. */
    public synchronized boolean completed(long nowMs) {
        if (state != State.ACCEPTED) return false;
        state = State.COMPLETED;
        finishedAtMs = nowMs;
        return true;
    }

    public synchronized boolean cancelled(long nowMs) {
        if (state != State.ACCEPTED) return false;
        state = State.CANCELLED;
        finishedAtMs = nowMs;
        return true;
    }

    /** The wait ran out. A callback that arrives after this cannot change the answer. */
    public synchronized boolean timedOut(long nowMs) {
        if (state != State.ACCEPTED) return false;
        state = State.TIMED_OUT;
        finishedAtMs = nowMs;
        return true;
    }

    public synchronized boolean interrupted(long nowMs) {
        if (state != State.ACCEPTED) return false;
        state = State.INTERRUPTED;
        finishedAtMs = nowMs;
        return true;
    }

    /** Stop, Pause, a takeover, a new goal, a moved screen or a refused action: nothing more may count. */
    public synchronized void invalidate() {
        if (finished()) return;
        state = State.INVALIDATED;
        finishedAtMs = System.currentTimeMillis();
    }

    public synchronized boolean finished() {
        return state == State.COMPLETED || state == State.CANCELLED || state == State.TIMED_OUT
                || state == State.INTERRUPTED || state == State.INVALIDATED;
    }

    /** True only when the phone completed it and nothing invalidated it afterwards. */
    public synchronized boolean verified() {
        return state == State.COMPLETED;
    }

    public synchronized State state() {
        return state;
    }

    public synchronized long acceptedAtMs() {
        return acceptedAtMs;
    }

    public synchronized long finishedAtMs() {
        return finishedAtMs;
    }

    /** One word for the journal, so a run can be counted instead of read. */
    public synchronized String word() {
        switch (state) {
            case COMPLETED:
                return "completed";
            case CANCELLED:
                return "cancelled";
            case TIMED_OUT:
                return "timed out";
            case INTERRUPTED:
                return "interrupted";
            case INVALIDATED:
                return "invalidated";
            case ACCEPTED:
                return "accepted";
            default:
                return "created";
        }
    }
}
