import com.freeslide.Checkpoint;

/**
 * The note a run leaves for the next one.
 *
 * The cases that matter are the ones a crash produces: a note with an action in flight, a note that is
 * damaged, a note from a different day, and a note that must never be mistaken for a reason to repeat a
 * send without asking.
 */
public class CheckpointTest {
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
        long now = 1_000_000_000_000L;
        String text = Checkpoint.encode("chat-1", "turn on wifi", "open settings, then wifi",
                "s3-1 COMPLETED SUCCESS: pressed", "", "", 7, now);
        Checkpoint.Saved s = Checkpoint.decode(text);
        check("a note reads back", s != null, "null");
        if (s == null) {
            System.out.println("1 failed");
            System.exit(1);
        }
        check("the goal comes back", s.goal.equals("turn on wifi"), s.goal);
        check("the plan comes back", s.plan.equals("open settings, then wifi"), s.plan);
        check("the chat comes back", s.chatId.equals("chat-1"), s.chatId);
        check("the last confirmed action comes back", s.lastConfirmed.startsWith("s3-1"), s.lastConfirmed);
        check("the step comes back", s.step == 7, "" + s.step);
        check("nothing is in flight", !s.hasPending(), s.pending);
        check("a note with nothing in flight is not risky", !s.unknownRisky(), "risky");

        // A newline in the goal must not break the format.
        Checkpoint.Saved nl = Checkpoint.decode(Checkpoint.encode("c", "line one\nline two", "", "", "", "", 1, now));
        check("a goal with a newline survives", nl != null && nl.goal.equals("line one\nline two"),
                nl == null ? "null" : nl.goal);
        Checkpoint.Saved bs = Checkpoint.decode(Checkpoint.encode("c", "a\\b", "", "", "", "", 1, now));
        check("a backslash survives", bs != null && bs.goal.equals("a\\b"), bs == null ? "null" : bs.goal);

        // The action that was in flight.
        Checkpoint.Saved risky = Checkpoint.decode(Checkpoint.encode("c", "send a message", "", "",
                "press 4", "ASK", 9, now));
        check("an action in flight is remembered", risky != null && risky.hasPending(), "no pending");
        check("an action in flight in the ask group is risky", risky != null && risky.unknownRisky(), "not risky");
        Checkpoint.Saved never = Checkpoint.decode(Checkpoint.encode("c", "x", "", "", "press 9", "NEVER", 3, now));
        check("an action in flight that is always refused is risky too",
                never != null && never.unknownRisky(), "not risky");
        Checkpoint.Saved free = Checkpoint.decode(Checkpoint.encode("c", "x", "", "", "scroll down", "FREE", 3, now));
        check("a free action in flight is not risky", free != null && !free.unknownRisky(), "risky");

        // Damaged and foreign notes.
        check("an empty note is nothing", Checkpoint.decode("") == null, "decoded");
        check("a note with no version is nothing", Checkpoint.decode("goal=hello\n") == null, "decoded");
        check("a note from a newer format is nothing",
                Checkpoint.decode("version=99\ngoal=hello\n") == null, "decoded");
        check("a note with no goal and no chat is nothing",
                Checkpoint.decode("version=1\nplan=something\n") == null, "decoded");
        check("garbage is nothing", Checkpoint.decode("\u0000\u0001not a note") == null, "decoded");

        // Age.
        check("a fresh note is not stale", !s.stale(now + 60_000), "stale");
        check("a note from yesterday is stale", s.stale(now + Checkpoint.MAX_AGE_MS + 1), "not stale");
        check("a note with no time is stale",
                Checkpoint.decode(Checkpoint.encode("c", "g", "", "", "", "", 1, 0)).stale(now), "not stale");
        check("a note from the future is stale", s.stale(now - 60_000), "not stale");

        // The summary the model reads.
        String summary = risky.summary();
        check("the summary names the goal", summary.contains("send a message"), summary);
        check("the summary names the action in flight", summary.contains("press 4"), summary);
        check("the summary says the group", summary.contains("ASK"), summary);

        // It is small: this is a note, not a log.
        check("a note is under a kilobyte", text.length() < 1024, "" + text.length());

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
