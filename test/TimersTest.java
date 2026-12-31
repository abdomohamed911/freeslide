import com.freeslide.Timers;

/**
 * The run asked for 7 minutes set 8 minutes 13 seconds and passed, because the check only asked that the answer
 * carried some value. Another set 7 seconds for 7 minutes and the screen looked right. A duration has to be compared.
 */
public class TimersTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Timers.asked("start a 7 minute timer") == 420, "7 minutes is 420 seconds");
        ok(Timers.asked("set a timer for 90 seconds") == 90, "90 seconds");
        ok(Timers.asked("1 hour 30 minute timer") == 5400, "an hour and a half");
        ok(Timers.asked("open the clock") == 0, "no timer asked for is 0");

        ok(Timers.shown("Timer for 7 seconds") == 7, "Clock's setup field reads in seconds");
        ok(Timers.shown("5m Timer 04:45") == 285, "a counting clock reads as seconds");
        ok(Timers.shown("1:02:03") == 3723, "hours are read too");
        ok(Timers.shown("Alarms, Clock, Timers") == 0, "no number is no countdown");

        // The device failure: 7 minutes asked, 8m 13s on screen, and it passed.
        ok(!Timers.problem("start a 7 minute timer", "8m 13s", 60).isEmpty(),
                "8m 13s for a 7 minute timer is refused");
        // And the other one: 7 seconds on a screen that looks right.
        ok(!Timers.problem("start a 7 minute timer", "Timer for 7 seconds", 20).isEmpty(),
                "7 seconds for a 7 minute timer is refused");

        // A countdown that has been running is still the timer he asked for.
        ok(Timers.problem("start a 7 minute timer", "06:20", 45).isEmpty(),
                "six minutes twenty after forty five seconds is the same timer");
        ok(Timers.problem("start a 5 minute timer", "05:00", 3).isEmpty(), "a fresh five minute timer passes");
        ok(Timers.problem("start a 7 minute timer", "Alarms, Clock", 10).isEmpty(),
                "a screen with no countdown is not this check's business");

        ok(Timers.words(493).equals("8 minutes 13 seconds"), "seconds in words");
        ok(Timers.words(420).equals("7 minutes"), "minutes in words");

        System.out.println("TimersTest ok: " + checks + " checks");
    }
}
