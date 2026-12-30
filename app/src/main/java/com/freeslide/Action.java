package com.freeslide;

/**
 * One action on the phone, as a record instead of a line of prose.
 *
 * Every action gets an id, the task it belongs to, a timeout, and a state that only moves forward. The
 * point is that "did it run?" can be answered afterwards without reading the model's own account of it:
 * the record says when it started, when it finished, what it was verified against, and how it ended.
 *
 * The states are the ones a person would name: created, waiting for approval, approved, executing,
 * completed, failed, cancelled. A transition that is not legal is refused rather than applied, so a
 * cancelled action cannot later be reported as completed.
 */
public final class Action {

    public enum State { CREATED, WAITING_APPROVAL, APPROVED, EXECUTING, COMPLETED, FAILED, CANCELLED, BLOCKED }

    public final String id;
    public final String taskId;
    public final String command;
    public final long timeoutMs;
    public final long createdAtMs;

    private State state = State.CREATED;
    private long executingAtMs = 0;
    private long finishedAtMs = 0;
    private String result = "";
    private String outcome = "";
    private long verifiedBy = 0;
    private Failure.Category failure = Failure.Category.NONE;
    private int attempt = 1;

    public Action(String id, String taskId, String command, long timeoutMs, long nowMs) {
        this.id = id == null ? "" : id;
        this.taskId = taskId == null ? "" : taskId;
        this.command = command == null ? "" : command;
        this.timeoutMs = timeoutMs <= 0 ? 10_000 : timeoutMs;
        this.createdAtMs = nowMs;
    }

    /**
     * How long this kind of action is allowed to take before it is a timeout rather than a wait.
     *
     * Opening an app is the slow one: the phone has to start a process and draw a window. Everything
     * else is a gesture, and a gesture that has not landed in ten seconds is not going to.
     */
    public static long timeoutFor(String cmd) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(java.util.Locale.ROOT);
        if (c.equals("open")) return 20_000;
        if (c.equals("scroll") || c.equals("swipe") || c.equals("drag")) return 8_000;
        if (c.equals("wait")) return 15_000;
        return 10_000;
    }

    /** The states each state may move to. Nothing moves backwards, and the three ends are ends. */
    public static boolean legal(State from, State to) {
        if (from == null || to == null) return false;
        switch (from) {
            case CREATED:
                return to == State.WAITING_APPROVAL || to == State.APPROVED || to == State.EXECUTING
                        || to == State.CANCELLED || to == State.BLOCKED;
            case WAITING_APPROVAL:
                return to == State.APPROVED || to == State.CANCELLED || to == State.BLOCKED;
            case APPROVED:
                return to == State.EXECUTING || to == State.CANCELLED || to == State.BLOCKED;
            case EXECUTING:
                return to == State.COMPLETED || to == State.FAILED || to == State.CANCELLED
                        || to == State.BLOCKED;
            default:
                return false;
        }
    }

    /** Move the record on. False when the move is not legal, and then nothing changes. */
    public synchronized boolean move(State to, long nowMs) {
        if (!legal(state, to)) return false;
        state = to;
        if (to == State.EXECUTING) executingAtMs = nowMs;
        if (to == State.COMPLETED || to == State.FAILED || to == State.CANCELLED || to == State.BLOCKED) {
            finishedAtMs = nowMs;
        }
        return true;
    }

    public synchronized State state() {
        return state;
    }

    public synchronized boolean finished() {
        return state == State.COMPLETED || state == State.FAILED || state == State.CANCELLED
                || state == State.BLOCKED;
    }

    /** True when it is still running past the time it was allowed. */
    public synchronized boolean expired(long nowMs) {
        return state == State.EXECUTING && executingAtMs > 0 && nowMs - executingAtMs > timeoutMs;
    }

    public synchronized void setResult(String r) {
        result = r == null ? "" : r;
    }

    public synchronized String result() {
        return result;
    }

    /** Why it failed, in the owner's words, empty when it did not. */
    public synchronized void setFailure(Failure.Category c) {
        failure = c == null ? Failure.Category.NONE : c;
    }

    public synchronized Failure.Category failure() {
        return failure;
    }

    public synchronized void setOutcome(String o) {
        outcome = o == null ? "" : o;
    }

    public synchronized String outcome() {
        return outcome;
    }

    /** The observation that checked this action, 0 when it was not checked against one. */
    public synchronized void verifiedBy(long observationId) {
        verifiedBy = observationId;
    }

    public synchronized long verifiedBy() {
        return verifiedBy;
    }

    public synchronized long executingAtMs() {
        return executingAtMs;
    }

    public synchronized long finishedAtMs() {
        return finishedAtMs;
    }

    public synchronized int attempt() {
        return attempt;
    }

    /** A retry of the same command is a new attempt of the same record, not a new action. */
    public synchronized void retry() {
        attempt++;
    }

    /** The verdict the action's own result line carries, as the state the record ends in. */
    public static State fromOutcome(Outcome.Kind kind) {
        if (kind == null) return State.FAILED;
        switch (kind) {
            case SUCCESS:
                return State.COMPLETED;
            case CANCELLED:
                return State.CANCELLED;
            case UNCERTAIN:
                // The command was accepted but nothing proved it did anything. The attempt finished; what
                // it achieved is unknown, and the outcome says so.
                return State.COMPLETED;
            case TIMED_OUT:
            case FAILED:
            default:
                return State.FAILED;
        }
    }

    /** One line for the journal: the id, the state, the verdict and the result. */
    public synchronized String line() {
        StringBuilder sb = new StringBuilder(id);
        if (!taskId.isEmpty()) sb.append(" task=").append(taskId);
        sb.append(' ').append(state);
        if (!outcome.isEmpty()) sb.append(' ').append(outcome);
        if (failure != Failure.Category.NONE) sb.append(" [").append(Failure.word(failure)).append(']');
        if (attempt > 1) sb.append(" attempt ").append(attempt);
        if (verifiedBy > 0) sb.append(" verified by observation #").append(verifiedBy);
        if (!result.isEmpty()) sb.append(": ").append(result);
        return sb.toString();
    }
}
