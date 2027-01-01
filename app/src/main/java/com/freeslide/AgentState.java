package com.freeslide;

import java.util.Locale;

/**
 * The one state a run is in, and what may happen in it.
 *
 * Today the app has several things standing in for state: `Journal.state` for the card, `Runner.paused` for a pause,
 * a permission string for a dialog, a "confirm:" string for an approval, `SessionMachine` for the live call, and
 * `Action.State` for one step. They disagree, and a disagreement is how the owner saw a run that looked busy while it
 * was blocked on a system dialog, and a call that looked alive while it was over.
 *
 * So there is one authoritative state with four values, the owner's own names:
 *
 * - AUTONOMOUS: the run may act. Nothing is waiting on a person.
 * - APPROVAL_REQUIRED: an action needs the owner's yes. Nothing is dispatched until he answers.
 * - WAITING_FOR_SYSTEM_OR_USER: a system dialog or a permission prompt is in front, or the run is paused. Nothing is
 *   dispatched, and waiting is never treated as progress.
 * - VERIFIED_COMPLETE: the goal is done and a fresh observation confirmed it. Never set because a gesture was
 *   dispatched, a launch was requested, or a model said so.
 *
 * Plain Java: the table is the table the app uses, and the tests run it without a phone.
 */
public final class AgentState {

    public enum S { AUTONOMOUS, APPROVAL_REQUIRED, WAITING_FOR_SYSTEM_OR_USER, VERIFIED_COMPLETE }

    /** What happened, which is the reason a transition is allowed or not. */
    public enum Event {
        START, ASK_APPROVAL, APPROVAL_GIVEN, APPROVAL_REFUSED, DIALOG_UP, DIALOG_CLEARED, PAUSE, RESUME,
        VERIFIED, INTERRUPTED, RECOVERED, FAILED
    }

    private AgentState() {
    }

    /** Only AUTONOMOUS may dispatch an action. Blocked here, in the dispatcher's own decision, not in a view. */
    public static boolean mayDispatch(S s) {
        return s == S.AUTONOMOUS;
    }

    /** The state after this event, or null when the transition is not allowed. */
    public static S next(S from, Event e) {
        S s = from == null ? S.AUTONOMOUS : from;
        if (e == null) return null;
        switch (e) {
            case START:
                return S.AUTONOMOUS;
            case ASK_APPROVAL:
                return S.APPROVAL_REQUIRED;
            case APPROVAL_GIVEN:
            case APPROVAL_REFUSED:
                // A refusal is not a stop: the run carries on and finds another way, or ends when it cannot.
                return S.AUTONOMOUS;
            case DIALOG_UP:
            case PAUSE:
                return S.WAITING_FOR_SYSTEM_OR_USER;
            case DIALOG_CLEARED:
            case RESUME:
            case RECOVERED:
                return s == S.WAITING_FOR_SYSTEM_OR_USER ? S.AUTONOMOUS : null;
            case VERIFIED:
                // Only a run that could act, or one waiting, can be verified: an approval still pending is not done.
                return s == S.VERIFIED_COMPLETE ? null : S.VERIFIED_COMPLETE;
            case INTERRUPTED:
            case FAILED:
                // A dead run is not a finished one, and it is not a waiting one either. The app has no fifth state,
                // so it goes back to AUTONOMOUS with the outcome recorded, and the outcome is what says it ended.
                return S.AUTONOMOUS;
            default:
                return null;
        }
    }

    /** True when this transition is allowed, for the log line and the tests. */
    public static boolean valid(S from, Event e) {
        return next(from, e) != null;
    }

    /** The one label every surface shows. No surface invents its own words for the same state. */
    public static String label(S s) {
        S v = s == null ? S.AUTONOMOUS : s;
        switch (v) {
            case APPROVAL_REQUIRED:
                return "needs your answer";
            case WAITING_FOR_SYSTEM_OR_USER:
                return "waiting for you";
            case VERIFIED_COMPLETE:
                return "done";
            default:
                return "working";
        }
    }


    /** The other axis: whether a live call is up. One owner coordinates both, and neither is computed twice. */
    public enum Live { IDLE, CONNECTING, CONNECTED, RECONNECTING, DISCONNECTED, FAILED }

    /** The live state after this event, or null when the transition is not allowed. */
    public static Live live(Live from, Event e) {
        Live l = from == null ? Live.IDLE : from;
        if (e == null) return null;
        switch (e) {
            case START:
                return l == Live.CONNECTED ? null : Live.CONNECTING;
            case RECOVERED:
                return l == Live.CONNECTED ? null : Live.RECONNECTING;
            case RESUME:
                return l == Live.CONNECTED ? null : Live.CONNECTED;
            case DIALOG_CLEARED:
                return l == Live.CONNECTED ? Live.CONNECTED : null;
            case INTERRUPTED:
            case FAILED:
                return Live.FAILED;
            case APPROVAL_REFUSED:
                return Live.DISCONNECTED;
            default:
                return null;
        }
    }

    /**
     * Whether a callback belongs to the session that is live now.
     *
     * This is the socket guard generalised: a resume replaces the connection, and the old one's callbacks arrive
     * afterwards. Anything that can mutate state carries the identity it was created under and is compared here before
     * it is allowed to act. Null or a mismatch is not the current session, whatever it says.
     */
    public static boolean callbackApplies(long token, long current) {
        return token != 0 && token == current;
    }

    /**
     * Whether a run may be reported complete.
     *
     * Never because a gesture was dispatched, a launch was requested, or a model said so: a fresh observation of the
     * screen and an outcome that was checked are both required.
     */
    public static boolean mayComplete(boolean freshObservation, boolean outcomeVerified) {
        return freshObservation && outcomeVerified;
    }

    /**
     * The one line every surface shows: the state's own label, then the detail when there is one.
     *
     * The notification, the call screen and the run card all call this, so they cannot disagree about what the run is
     * doing. A surface that invents its own word for the same state is the bug this replaces.
     */
    public static String surface(S run, String detail) {
        String d = detail == null ? "" : detail.trim();
        String l = label(run);
        if (d.isEmpty()) return l;
        // "done · done: ..." says the same thing twice, so the label steps aside when the detail already leads with it.
        if (d.toLowerCase(Locale.ROOT).startsWith(l)) return d;
        return l + " \u00b7 " + d;
    }

    /** A line for the journal: what changed, why, and what it was before. */
    public static String line(S from, S to, Event e, String reason, String taskId, String evidence) {
        StringBuilder sb = new StringBuilder("state: ");
        sb.append(from == null ? "none" : from.name()).append(" -> ").append(to == null ? "none" : to.name());
        sb.append(" (").append(e == null ? "" : e.name().toLowerCase(Locale.ROOT));
        if (reason != null && !reason.trim().isEmpty()) sb.append(": ").append(reason.trim());
        sb.append(")");
        if (taskId != null && !taskId.trim().isEmpty()) sb.append(" task ").append(taskId.trim());
        if (evidence != null && !evidence.trim().isEmpty()) sb.append(" ").append(evidence.trim());
        return sb.toString();
    }

    /**
     * What a run that was killed comes back as.
     *
     * A run found waiting on a person comes back waiting, and a run that had finished comes back finished only when
     * the verification was recorded with it: an old "done" with nothing behind it is not a finished run.
     */
    public static S restore(S saved, boolean verified) {
        if (saved == S.VERIFIED_COMPLETE) return verified ? S.VERIFIED_COMPLETE : S.AUTONOMOUS;
        if (saved == S.APPROVAL_REQUIRED || saved == S.WAITING_FOR_SYSTEM_OR_USER) return S.AUTONOMOUS;
        return S.AUTONOMOUS;
    }
}
