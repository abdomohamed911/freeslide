import com.freeslide.Timers;

/**
 * The system timer path is only for a timer the goal names, and only when the goal names a duration. An alarm, a
 * stopwatch or a goal with no number is not this path, and a failed intent is never a success.
 */
public class ClockTimerTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Timers.wanted("start a 7 minute timer") == 420, "a 7 minute timer is asked of the system");
        ok(Timers.wanted("set a 12 minute timer in the clock app") == 720, "12 minutes");
        ok(Timers.wanted("start a countdown for 90 seconds") == 90, "a countdown counts as a timer");

        ok(Timers.wanted("set an alarm for 7 minutes from now") == 0, "an alarm is not this path");
        ok(Timers.wanted("start the stopwatch") == 0, "a stopwatch is not this path");
        ok(Timers.wanted("open the clock app") == 0, "no timer named is not this path");
        ok(Timers.wanted("start a timer") == 0, "a timer with no duration has nothing to set");
        ok(Timers.wanted(null) == 0, "nothing to go on");

        ok(Timers.told(420).contains("7 minutes"), "the model is told the duration in words");
        ok(Timers.told(420).contains("do not set it again"), "and not to set it twice");

        System.out.println("ClockTimerTest ok: " + checks + " checks");
    }
}
