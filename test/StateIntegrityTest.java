import com.freeslide.AgentState;
import com.freeslide.AgentState.Event;
import com.freeslide.AgentState.Live;
import com.freeslide.AgentState.S;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The three mismatches the owner reproduced today, written as tests from the logs, plus the live axis and the rule that
 * makes a stale callback harmless. A screenshot showing the right label is not enough: the state, the dispatcher and
 * every surface must agree.
 */
public class StateIntegrityTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        // 1. DIALOG STALL. A permission prompt moves the run to waiting at once, and nothing is dispatched there.
        S afterDialog = AgentState.next(S.AUTONOMOUS, Event.DIALOG_UP);
        ok(afterDialog == S.WAITING_FOR_SYSTEM_OR_USER, "a dialog puts the run in waiting");
        ok(!AgentState.mayDispatch(afterDialog), "a waiting run dispatches nothing");
        ok(!AgentState.label(afterDialog).equals("working"), "the waiting label is not the working one");

        // 2. LAUNCHER MISMATCH. A run is not complete because it sits somewhere: it needs a fresh look and a check.
        ok(!AgentState.mayComplete(false, false), "no observation, no completion");
        ok(!AgentState.mayComplete(true, false), "an observation alone is not a verified outcome");
        ok(!AgentState.mayComplete(false, true), "a verified outcome with no fresh look is not completion");
        ok(AgentState.mayComplete(true, true), "a fresh look and a verified outcome is completion");

        // 3. CURSOR MISMATCH. The UI may only announce what was rendered and dispatched together.
        String paths = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(paths.contains("Places.path("), "the cursor and the gesture come from one decision");
        ok(paths.contains("cursor.approach(points"), "the same points are drawn and dispatched");

        // 4. LIVE AXIS, and the stale callback rule.
        ok(AgentState.live(Live.IDLE, Event.START) == Live.CONNECTING, "starting a call connects");
        ok(AgentState.live(Live.CONNECTING, Event.RESUME) == Live.CONNECTED, "a resumed session is connected");
        ok(AgentState.live(Live.CONNECTED, Event.START) == null, "a live call is not started twice");
        ok(AgentState.live(Live.CONNECTED, Event.RECOVERED) == null, "a live call is not reconnected from nothing");
        ok(AgentState.live(Live.RECONNECTING, Event.RESUME) == Live.CONNECTED, "a reconnect lands connected");
        ok(AgentState.live(Live.CONNECTED, Event.INTERRUPTED) == Live.FAILED, "an interrupted call has failed");
        ok(AgentState.live(Live.CONNECTED, Event.FAILED) == Live.FAILED, "a failed call has failed");

        ok(AgentState.callbackApplies(7, 7), "the current session's callback applies");
        ok(!AgentState.callbackApplies(6, 7), "a replaced session's callback does not apply");
        ok(!AgentState.callbackApplies(0, 7), "a callback with no identity does not apply");

        // 5. The dispatcher refuses in code, not in a view.
        ok(paths.contains("AgentState.mayDispatch(Journal.agent)"), "the dispatcher checks the authoritative state");
        String journal = Files.readString(Path.of("app/src/main/java/com/freeslide/Journal.java"),
                StandardCharsets.UTF_8);
        ok(journal.contains("public static volatile AgentState.S agent"), "one field holds the state");
        ok(journal.contains("if (s == State.DONE) agent = AgentState.S.VERIFIED_COMPLETE"),
                "the view's done is the verified state and nothing else");
        ok(journal.contains("AgentState.line(from, next, event"), "every transition is logged with its reason");

        System.out.println("StateIntegrityTest: " + checks + " checks ok");
    }
}
