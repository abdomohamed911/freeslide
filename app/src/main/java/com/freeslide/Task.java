package com.freeslide;

/**
 * One task as a record, not as a sentence in a log.
 *
 * A run used to leave behind an outcome word and whatever lines happened to be written. That is not
 * enough to say afterwards what was asked, how far it got, what it last saw, what it last did that
 * worked, whether an approval was waiting, and why it ended. So the task is a record with those fields,
 * and two of them are rules: it is not done without evidence, and it has not failed without a reason.
 *
 * Plain Java, so both rules are tested without a phone.
 */
public final class Task {

    public enum State { RUNNING, DONE, FAILED, STOPPED }

    private final String id;
    private final String goal;
    private int step = 0;
    private String plan = "";
    private State state = State.RUNNING;
    private String lastObservation = "";
    private String lastGood = "";
    private String pendingApproval = "";
    private String evidence = "";
    private String failure = "";
    private Failure.Category failureCategory = Failure.Category.NONE;
    private final long startedAtMs;

    public Task(String id, String goal) {
        this.id = id == null ? "" : id;
        this.goal = goal == null ? "" : goal;
        this.startedAtMs = System.currentTimeMillis();
    }

    public synchronized String id() {
        return id;
    }

    public synchronized String goal() {
        return goal;
    }

    public synchronized State state() {
        return state;
    }

    /** A step boundary: what is planned now, and what the screen showed when it was planned. */
    public synchronized void step(int n, String planNow, String observed) {
        step = n;
        if (planNow != null) plan = planNow;
        if (observed != null) lastObservation = observed;
    }

    /** The last action that was verified to have worked. A failure never overwrites it. */
    public synchronized void good(String action) {
        if (action != null && !action.trim().isEmpty()) lastGood = action;
    }

    public synchronized void awaiting(String what) {
        pendingApproval = what == null ? "" : what;
    }

    public synchronized void answered() {
        pendingApproval = "";
    }

    /**
     * Done, but only with evidence: the thing that was seen that proves the goal was reached. Without it
     * the task stays running, because "it said it finished" is not evidence.
     */
    public synchronized boolean done(String whatWasSeen) {
        if (whatWasSeen == null || whatWasSeen.trim().isEmpty()) return false;
        if (state != State.RUNNING) return false;
        evidence = whatWasSeen.trim();
        pendingApproval = "";
        state = State.DONE;
        return true;
    }

    /** Failed, but only with a reason: what stopped it, and in which category. */
    public synchronized boolean fail(Failure.Category category, String why) {
        if (why == null || why.trim().isEmpty()) return false;
        if (state != State.RUNNING) return false;
        failureCategory = category == null ? Failure.Category.OTHER : category;
        failure = why.trim();
        pendingApproval = "";
        state = State.FAILED;
        return true;
    }

    public synchronized boolean stop(String why) {
        if (state != State.RUNNING) return false;
        failure = why == null ? "" : why.trim();
        failureCategory = Failure.Category.NONE;
        pendingApproval = "";
        state = State.STOPPED;
        return true;
    }

    public synchronized String evidence() {
        return evidence;
    }

    public synchronized String failureReason() {
        return failure;
    }

    public synchronized Failure.Category failureCategory() {
        return failureCategory;
    }

    public synchronized long startedAtMs() {
        return startedAtMs;
    }

    /** One journal line: everything the record holds, short enough to read in a log. */
    public synchronized String line() {
        StringBuilder sb = new StringBuilder();
        sb.append("task ").append(id).append(" ").append(state)
                .append(" step ").append(step)
                .append(" goal=").append(quote(goal, 80));
        if (!plan.isEmpty()) sb.append(" plan=").append(quote(plan, 80));
        if (!lastObservation.isEmpty()) sb.append(" saw=").append(quote(lastObservation, 80));
        if (!lastGood.isEmpty()) sb.append(" last_good=").append(quote(lastGood, 80));
        if (!pendingApproval.isEmpty()) sb.append(" waiting_on=").append(quote(pendingApproval, 80));
        if (!evidence.isEmpty()) sb.append(" evidence=").append(quote(evidence, 120));
        if (!failure.isEmpty()) sb.append(" reason=").append(quote(failure, 120))
                .append(" (").append(Failure.word(failureCategory)).append(')');
        return sb.toString();
    }

    private static String quote(String s, int max) {
        String t = s == null ? "" : s.replace('\n', ' ').trim();
        if (t.length() > max) t = t.substring(0, max) + "…";
        return "\"" + t + "\"";
    }
}
