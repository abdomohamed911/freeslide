import com.freeslide.AgentState;
import com.freeslide.AgentState.Event;
import com.freeslide.AgentState.S;

/**
 * The four states the owner named, the transitions between them, and the rules that make them mean something:
 * nothing is dispatched while waiting, and nothing is complete because a gesture was sent.
 */
public class AgentStateTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        // Every valid transition.
        ok(AgentState.next(S.AUTONOMOUS, Event.ASK_APPROVAL) == S.APPROVAL_REQUIRED, "asking for approval");
        ok(AgentState.next(S.APPROVAL_REQUIRED, Event.APPROVAL_GIVEN) == S.AUTONOMOUS, "a yes carries on");
        ok(AgentState.next(S.APPROVAL_REQUIRED, Event.APPROVAL_REFUSED) == S.AUTONOMOUS, "a no carries on too");
        ok(AgentState.next(S.AUTONOMOUS, Event.DIALOG_UP) == S.WAITING_FOR_SYSTEM_OR_USER, "a dialog waits");
        ok(AgentState.next(S.WAITING_FOR_SYSTEM_OR_USER, Event.DIALOG_CLEARED) == S.AUTONOMOUS, "a cleared dialog resumes");
        ok(AgentState.next(S.AUTONOMOUS, Event.PAUSE) == S.WAITING_FOR_SYSTEM_OR_USER, "a pause waits");
        ok(AgentState.next(S.WAITING_FOR_SYSTEM_OR_USER, Event.RESUME) == S.AUTONOMOUS, "resume carries on");
        ok(AgentState.next(S.AUTONOMOUS, Event.VERIFIED) == S.VERIFIED_COMPLETE, "a verified run is complete");

        // Every invalid transition: a dialog clearing when nothing was waiting is not a state change to invent.
        ok(AgentState.next(S.AUTONOMOUS, Event.DIALOG_CLEARED) == null, "nothing was waiting, so nothing clears");
        ok(AgentState.next(S.AUTONOMOUS, Event.RESUME) == null, "nothing was paused, so nothing resumes");
        ok(AgentState.next(S.VERIFIED_COMPLETE, Event.VERIFIED) == null, "a finished run is not finished twice");
        ok(!AgentState.valid(S.APPROVAL_REQUIRED, Event.DIALOG_CLEARED), "an approval is not cleared by a dialog");

        // The rule that matters: only an autonomous run may dispatch.
        ok(AgentState.mayDispatch(S.AUTONOMOUS), "an autonomous run may act");
        ok(!AgentState.mayDispatch(S.APPROVAL_REQUIRED), "nothing is dispatched while an approval is pending");
        ok(!AgentState.mayDispatch(S.WAITING_FOR_SYSTEM_OR_USER), "nothing is dispatched while a dialog is up");
        ok(!AgentState.mayDispatch(S.VERIFIED_COMPLETE), "a finished run dispatches nothing");

        // Completion is never inferred from the state you were in: it needs the verification event.
        ok(AgentState.next(S.AUTONOMOUS, Event.DIALOG_UP) != S.VERIFIED_COMPLETE, "a dialog never completes a run");
        ok(AgentState.next(S.APPROVAL_REQUIRED, Event.APPROVAL_GIVEN) != S.VERIFIED_COMPLETE,
                "a yes is not a completion");

        // Coming back after a kill: waiting does not come back waiting, and an unverified done is not done.
        ok(AgentState.restore(S.WAITING_FOR_SYSTEM_OR_USER, false) == S.AUTONOMOUS, "a waiting run comes back able to act");
        ok(AgentState.restore(S.APPROVAL_REQUIRED, false) == S.AUTONOMOUS, "a pending approval comes back to the run");
        ok(AgentState.restore(S.VERIFIED_COMPLETE, false) == S.AUTONOMOUS, "an unverified done is not done");
        ok(AgentState.restore(S.VERIFIED_COMPLETE, true) == S.VERIFIED_COMPLETE, "a verified done stays done");

        // One label per state, and the same words wherever they are drawn.
        ok(AgentState.label(S.AUTONOMOUS).equals("working"), "the working label");
        ok(AgentState.label(S.APPROVAL_REQUIRED).equals("needs your answer"), "the approval label");
        ok(AgentState.label(S.WAITING_FOR_SYSTEM_OR_USER).equals("waiting for you"), "the waiting label");
        ok(AgentState.label(S.VERIFIED_COMPLETE).equals("done"), "the done label");

        // The log line carries the reason, the task and the evidence.
        String line = AgentState.line(S.AUTONOMOUS, S.WAITING_FOR_SYSTEM_OR_USER, Event.DIALOG_UP,
                "screen capture consent", "t-42", "observation #7");
        ok(line.startsWith("state: AUTONOMOUS -> WAITING_FOR_SYSTEM_OR_USER"), "the line names both states");
        ok(line.contains("dialog_up"), "the line names the event");
        ok(line.contains("screen capture consent"), "the line carries the reason");
        ok(line.contains("t-42"), "the line carries the task");
        ok(line.contains("observation #7"), "the line carries the evidence");

        System.out.println("AgentStateTest: " + checks + " checks ok");
    }
}
