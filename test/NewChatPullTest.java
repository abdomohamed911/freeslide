import com.freeslide.NewChatPull;

/** The drag-up commits past the threshold, settles below it, and gives up on anything else. */
public class NewChatPullTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        NewChatPull p = new NewChatPull();

        ok(!p.down(false), "a pull that starts away from the bottom does not arm");
        ok(!p.move(-200, 1), "and moving does nothing");
        ok(!p.released(), "and releasing starts no chat");

        ok(p.down(true), "a pull at the bottom arms");
        ok(!p.past(), "and starts below the threshold");
        ok(p.progress() == 0f, "with no ring yet");

        ok(!p.move(-48, 1), "half way is not a crossing");
        ok(Math.abs(p.progress() - 0.5f) < 0.01f, "half way draws half a ring");
        ok(p.showing(), "the ring is showing");

        ok(p.move(-96, 1), "reaching 96 dp crosses the threshold");
        ok(p.past(), "and it is past");
        ok(p.progress() == 1f, "the ring is full");
        ok(p.released(), "releasing past the threshold starts a new chat");
        ok(!p.past(), "and the pull is over");

        // Pulling back under the threshold disarms.
        ok(p.down(true), "a second pull arms");
        p.move(-120, 1);
        ok(p.past(), "past the threshold");
        p.move(-40, 1);
        ok(!p.past(), "pulling back under it disarms");
        ok(!p.released(), "so the release does nothing");

        // A second finger gives up.
        p.down(true);
        p.move(-80, 1);
        ok(!p.move(-90, 2), "a second finger aborts");
        ok(!p.released(), "and nothing starts");

        // A cancelled event or a rotation gives up.
        p.down(true);
        p.move(-90, 1);
        p.abort();
        ok(!p.released(), "an aborted pull starts nothing");
        ok(p.progress() == 0f, "and the ring is gone");

        // A running task disables it entirely, and the drawer and the top bar are still there for it.
        NewChatPull running = new NewChatPull();
        running.disabled(true);
        ok(!running.down(true), "no pull while a task runs");
        ok(running.disabled(), "and it says so");
        running.disabled(false);
        ok(running.down(true), "after the task it works again");

        // Downward travel is not a pull.
        NewChatPull down = new NewChatPull();
        down.down(true);
        down.move(60, 1);
        ok(down.progress() == 0f, "a downward drag draws no ring");

        System.out.println("NewChatPullTest ok: " + checks + " checks");
    }
}
