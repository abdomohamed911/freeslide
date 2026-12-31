import com.freeslide.Progress;

/**
 * The deadline and the real steps.
 *
 * The failure this guards: an answer that takes minutes with nothing on screen, or a call started with
 * no time left, or a step shown that never happened. The clock is driven here, so the test proves the
 * arithmetic instead of waiting 45 seconds.
 */
public class ProgressTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        long t0 = 1_000_000L;
        Progress p = new Progress(t0);
        ok(p.current().equals("Thinking"), "the first thing on screen is Thinking, before anything ran");
        ok(p.steps().isEmpty(), "and no step has been recorded yet");
        ok(p.callTimeout(t0) == Progress.CALL_MS, "the first call gets the full 20 seconds");
        ok(p.callTimeout(t0 + 500) == Progress.CALL_MS, "still 20 seconds half a second later");

        p.step("Searching the web", "Barcelona last match", t0 + 600);
        ok(p.current().equals("Searching the web"), "a step becomes the current one");
        ok(p.steps().size() == 1, "and it is recorded once");
        ok(p.steps().get(0).line().equals("Searching the web: Barcelona last match"), "with its detail on one line");

        // The 45 second budget: the per-call timeout shrinks to what is left.
        ok(p.callTimeout(t0 + 30_000) == 15_000, "after 30 seconds the next call gets only the 15 left");
        ok(p.callTimeout(t0 + 45_000) == 0, "at 45 seconds no call may start: zero means stop now");
        ok(p.callTimeout(t0 + 60_000) == 0, "and it stays zero");
        ok(p.expired(t0 + 45_000), "45 seconds is expired");
        ok(!p.expired(t0 + 44_999), "one millisecond earlier is not");
        ok(p.remaining(t0 + 50_000) == 0, "remaining never goes below zero");

        ok(p.summary(t0 + 6_000).equals("Worked for 6s"), "the summary is the real elapsed seconds");
        ok(p.summary(t0 + 65_000).equals("Worked for 1m 5s"), "and minutes when it takes that long");
        ok(p.details(t0 + 6_000).contains("0s  Searching the web: Barcelona last match"), "the details carry the step and its time");
        ok(p.details(t0 + 6_000).contains("Worked for 6s"), "and the total");

        Progress empty = new Progress(t0);
        ok(empty.details(t0 + 1_000).contains("Nothing ran yet"), "a run with no steps says so rather than inventing one");
        empty.step("  ", "x", t0);
        ok(empty.steps().isEmpty(), "a blank step is not recorded");

        // The model must not be able to start a call it has no time for.
        Progress late = new Progress(t0);
        ok(late.callTimeout(t0 + 44_500) == 500, "with half a second left the call gets half a second, not twenty");
        ok(late.callTimeout(t0 + 45_000) == 0, "and nothing at the deadline");

        System.out.println("  ok    progress: 45s total, 20s per call, shrinking timeout, zero at the deadline, real steps only");
        System.out.println("        " + checks + " checks");
    }
}
