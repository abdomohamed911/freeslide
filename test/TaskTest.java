import com.freeslide.Failure;
import com.freeslide.Task;

/** A task is not done without evidence and has not failed without a reason. */
public class TaskTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        Task t = new Task("t-1", "open Google and search for Barcelona last match");
        ok(t.state() == Task.State.RUNNING, "starts running");
        t.step(1, "read the screen", "Home: Google not in front");
        t.good("opened com.google.android.googlequicksearchbox");
        t.awaiting("press Allow on the consent dialog");
        String line = t.line();
        ok(line.contains("step 1"), "the line carries the step");
        ok(line.contains("waiting_on="), "the line carries the pending approval");
        ok(line.contains("last_good="), "the line carries the last good action");

        ok(!t.done(""), "done with no evidence is refused");
        ok(!t.done("   "), "done with blank evidence is refused");
        ok(t.state() == Task.State.RUNNING, "still running after a refused done");

        ok(t.done("results for Barcelona last match are on the screen"), "done with evidence");
        ok(t.state() == Task.State.DONE, "state is done");
        ok(t.evidence().contains("Barcelona"), "the evidence is kept");
        ok(!t.fail(Failure.Category.TARGET, "the app crashed"), "a finished task cannot then fail");
        ok(t.line().contains("evidence="), "the line carries the evidence");

        Task f = new Task("t-2", "send the message");
        ok(!f.fail(Failure.Category.TARGET, ""), "fail with no reason is refused");
        ok(f.state() == Task.State.RUNNING, "still running after a refused fail");
        ok(f.fail(Failure.Category.TARGET, "the target app went to the background"), "fail with a reason");
        ok(f.state() == Task.State.FAILED, "state is failed");
        ok(f.failureCategory() == Failure.Category.TARGET, "the category is kept");
        ok(f.line().contains("reason="), "the line carries the reason");
        ok(!f.done("it looked fine"), "a failed task cannot become done");

        Task s = new Task("t-3", "scroll the feed");
        ok(s.stop("stopped by the owner"), "stop is recorded");
        ok(s.state() == Task.State.STOPPED, "state is stopped");
        ok(!s.done("anything"), "a stopped task cannot become done");

        System.out.println("TaskTest ok: " + checks + " checks");
    }
}
