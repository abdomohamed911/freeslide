import com.freeslide.Task;
import com.freeslide.TaskCard;
import java.util.Arrays;
import java.util.List;

/** Each step carries its own verdict, and Done needs evidence. */
public class TaskCardTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(TaskCard.verdictOf("pressed 12 and the screen changed") == TaskCard.Verdict.DONE,
                "a press that landed is done");
        ok(TaskCard.verdictOf("blocked: the app in front is unknown") == TaskCard.Verdict.BLOCKED,
                "a blocked step says blocked");
        ok(TaskCard.verdictOf("denied by the owner: pay") == TaskCard.Verdict.BLOCKED,
                "a denied step says blocked");
        ok(TaskCard.verdictOf("failed: no element 9") == TaskCard.Verdict.FAILED, "a failure says failed");
        ok(TaskCard.verdictOf("error: tap needs x y") == TaskCard.Verdict.FAILED, "an error is a failure");
        ok(TaskCard.verdictOf("timed out waiting for the screen") == TaskCard.Verdict.FAILED,
                "a timeout is a failure");
        ok(TaskCard.verdictOf("no change on screen") == TaskCard.Verdict.UNCONFIRMED,
                "a step that changed nothing is not confirmed");
        ok(TaskCard.verdictOf("did something") == TaskCard.Verdict.UNCONFIRMED,
                "a step with no verdict in its words is not confirmed");
        ok(TaskCard.verdictOf(null) == TaskCard.Verdict.UNCONFIRMED, "no step is not confirmed");

        List<TaskCard.Row> rows = TaskCard.rows(Arrays.asList("pressed 3", "blocked: own screen",
                "failed: no such element", "no change on screen", "  ", "opened chrome", "pressed 4"));
        ok(rows.size() == 6, "at most six rows, and the blank one is dropped");
        ok(rows.get(rows.size() - 1).text.equals("pressed 4"), "newest last");
        ok(rows.get(0).verdict == TaskCard.Verdict.DONE, "the first shown is the earliest of the six");
        ok(TaskCard.rows(null).isEmpty(), "no steps, no rows");

        // Done only with evidence.
        Task t = new Task("t", "open chrome");
        ok(!TaskCard.showDone(t), "a running task is not done");
        t.done("the Chrome window is in front");
        ok(TaskCard.showDone(t), "a task with evidence is done");
        Task f = new Task("f", "x");
        f.fail(com.freeslide.Failure.Category.TARGET, "no such element");
        ok(!TaskCard.showDone(f), "a failed task never shows done");

        ok(TaskCard.stateLine("RUNNING", "com.android.chrome").equals("RUNNING · com.android.chrome"),
                "the state line carries the real app");
        ok(TaskCard.stateLine("RUNNING", "").equals("RUNNING"), "and nothing when the app is unknown");
        ok(TaskCard.stateLine(null, null).equals("IDLE"), "no state reads as idle");

        ok(TaskCard.mark(TaskCard.Verdict.DONE).equals("done"), "the done mark");
        ok(TaskCard.mark(TaskCard.Verdict.BLOCKED).equals("blocked"), "the blocked mark");
        ok(TaskCard.mark(TaskCard.Verdict.FAILED).equals("failed"), "the failed mark");
        ok(TaskCard.mark(TaskCard.Verdict.UNCONFIRMED).equals("not confirmed"), "the unconfirmed mark");


        // The done card read like a machine: "done: ... SUCCESS 4, UNCERTAIN 11, FAILED 3".
        ok(com.freeslide.TaskCard.plainEvidence("Opened the Clock app and deleted the 8:30 AM alarm. | SUCCESS 4, UNCERTAIN 11, FAILED 3")
                .equals("Opened the Clock app and deleted the 8:30 AM alarm."), "the tally is not in the sentence");
        ok(com.freeslide.TaskCard.plainEvidence("Deleted the alarm SUCCESS 4, UNCERTAIN 11")
                .equals("Deleted the alarm"), "nor when it follows without a bar");
        ok(com.freeslide.TaskCard.plainEvidence("Done.").equals("Done."), "a plain sentence is untouched");
        ok(com.freeslide.TaskCard.plainEvidence("").isEmpty(), "nothing stays nothing");

        System.out.println("TaskCardTest ok: " + checks + " checks");
    }
}
