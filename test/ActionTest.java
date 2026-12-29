import com.freeslide.Action;
import com.freeslide.Outcome;

/**
 * One action, as a record that can be checked afterwards.
 *
 * The cases here are the ones that used to be prose: it started, it was approved, it ran, it ended, and
 * a state cannot be undone. A cancelled action must never later read as completed, and an action that ran
 * past its timeout must say so.
 */
public class ActionTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        Action x = new Action("a1", "chat|goal", "press 5", 10_000, 1000);
        check("a new action is created", x.state() == Action.State.CREATED, "" + x.state());
        check("it carries its task", x.taskId.equals("chat|goal"), x.taskId);
        check("it carries its command", x.command.equals("press 5"), x.command);
        check("it is not finished yet", !x.finished(), "" + x.state());

        check("created moves to waiting for approval", x.move(Action.State.WAITING_APPROVAL, 1100), "refused");
        check("waiting moves to approved", x.move(Action.State.APPROVED, 1200), "refused");
        check("approved moves to executing", x.move(Action.State.EXECUTING, 1300), "refused");
        check("it records when it started running", x.executingAtMs() == 1300, "" + x.executingAtMs());
        check("it is not expired one second in", !x.expired(2300), "expired");
        check("it is expired after its timeout", x.expired(1300 + 10_000 + 1), "not expired");
        check("executing moves to completed", x.move(Action.State.COMPLETED, 2500), "refused");
        check("a completed action is finished", x.finished(), "" + x.state());
        check("it records when it finished", x.finishedAtMs() == 2500, "" + x.finishedAtMs());
        check("a completed action cannot go back to executing", !x.move(Action.State.EXECUTING, 2600), "allowed");
        check("a completed action cannot become cancelled", !x.move(Action.State.CANCELLED, 2600), "allowed");

        // A refusal is cancelled, not failed: nothing ran.
        Action refused = new Action("a2", "t", "press 1", 10_000, 0);
        refused.move(Action.State.WAITING_APPROVAL, 0);
        check("a denied approval cancels the action", refused.move(Action.State.CANCELLED, 10), "refused");
        check("a cancelled action is finished", refused.finished(), "" + refused.state());
        check("a cancelled action cannot become completed", !refused.move(Action.State.COMPLETED, 20), "allowed");

        // A free action skips approval and runs directly.
        Action free = new Action("a3", "t", "scroll down", 8000, 0);
        check("a free action can go straight to executing", free.move(Action.State.EXECUTING, 5), "refused");
        check("an action that never ran is not expired", !new Action("a4", "t", "open x", 20_000, 0).expired(99_999),
                "expired");

        // The verdict becomes the ending.
        check("a success ends completed", Action.fromOutcome(Outcome.Kind.SUCCESS) == Action.State.COMPLETED,
                "" + Action.fromOutcome(Outcome.Kind.SUCCESS));
        check("a failure ends failed", Action.fromOutcome(Outcome.Kind.FAILED) == Action.State.FAILED,
                "" + Action.fromOutcome(Outcome.Kind.FAILED));
        check("a timeout ends failed", Action.fromOutcome(Outcome.Kind.TIMED_OUT) == Action.State.FAILED,
                "" + Action.fromOutcome(Outcome.Kind.TIMED_OUT));
        check("a cancel ends cancelled", Action.fromOutcome(Outcome.Kind.CANCELLED) == Action.State.CANCELLED,
                "" + Action.fromOutcome(Outcome.Kind.CANCELLED));
        check("an uncertain action ends completed, with the verdict saying it was not proved",
                Action.fromOutcome(Outcome.Kind.UNCERTAIN) == Action.State.COMPLETED,
                "" + Action.fromOutcome(Outcome.Kind.UNCERTAIN));

        // The timeouts, by kind.
        check("opening an app gets the longest timeout", Action.timeoutFor("open") == 20_000,
                "" + Action.timeoutFor("open"));
        check("a press gets ten seconds", Action.timeoutFor("press") == 10_000, "" + Action.timeoutFor("press"));
        check("a scroll gets eight", Action.timeoutFor("scroll") == 8_000, "" + Action.timeoutFor("scroll"));
        check("an unknown command still gets a timeout", Action.timeoutFor("nonsense") == 10_000,
                "" + Action.timeoutFor("nonsense"));

        // The line the journal keeps.
        Action j = new Action("a5", "t", "press 2", 10_000, 0);
        j.move(Action.State.EXECUTING, 1);
        j.setResult("pressed");
        j.setOutcome("SUCCESS");
        j.verifiedBy(77);
        j.move(Action.State.COMPLETED, 2);
        String line = j.line();
        check("the journal line carries the id", line.contains("a5"), line);
        check("the journal line carries the state", line.contains("COMPLETED"), line);
        check("the journal line carries the observation it was verified by", line.contains("#77"), line);
        check("the journal line carries the result", line.contains("pressed"), line);

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
