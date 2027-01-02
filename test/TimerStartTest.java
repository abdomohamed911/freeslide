import com.freeslide.Timers;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A timer task fails at Start, not at the screen.
 *
 * The 1.44.76 round: "Open the Clock app and start a 7 minute timer". The run reached Clock's timer screen, pressed
 * Start on 00:00:00 (id timer_start_button), the press changed nothing twice, and the run ended on the no-progress
 * guard with seven actions spent. The duration was never entered. Two things follow: the line the run is given after
 * the system request has to match what the screen shows, and a Start pressed on an empty timer is refused rather than
 * spent.
 */
public class TimerStartTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        int wanted = Timers.asked("Open the Clock app and start a 7 minute timer");
        ok(wanted == 420, "the goal's duration is read as 420 seconds (" + wanted + ")");
        ok(Timers.wanted("Open the Clock app and start a 7 minute timer") == 420,
                "and the run's own entry point asks for it");

        ok(Timers.afterIntent(420, 0, false).contains("do not set a second one"),
                "when the app cannot read the timer back, the run is told not to duplicate it");
        ok(Timers.afterIntent(420, 0, false).contains("Timers list"),
                "and where to look to confirm the one the system started");
        ok(Timers.afterIntent(420, 0, true).contains("00:00:00"),
                "while a readable screen that shows nothing still means the request did not take");
        ok(Timers.afterIntent(420, 420).contains("do not set it again"),
                "when the screen shows the duration, the run is told it is set");
        String empty = Timers.afterIntent(420, 0);
        ok(empty.contains("00:00:00"), "when the screen shows nothing, the run is told the request did not take");
        ok(empty.contains("Set it on the keypad now"), "and told what to do instead");
        ok(empty.contains("Start pressed on an empty timer does nothing"), "and why Start must wait");
        String wrong = Timers.afterIntent(420, 493);
        ok(wrong.contains("8 minutes 13 seconds") && wrong.contains("7 minutes"),
                "when the screen shows another duration, both numbers are said");

        ok(Timers.shown("Timer for 7 minutes") == 420, "the timer's own row is read as 420 seconds");
        ok(Timers.shown("3:40\nTimer for 7 minutes") == 420,
                "and it wins over a bare 3:40 on the same screen, which is what the round read as 220");
        ok(Timers.shown("3:40") == 220, "a bare countdown is still read when there is no timer row");
        ok(!Timers.emptyStart("start a 7 minute timer", "press", "Start", "Timer 00:00:00\nStart").isEmpty(),
                "pressing Start on an empty timer is refused");
        ok(Timers.emptyStart("start a 7 minute timer", "press", "Start", "Timer 07:00\nPause").isEmpty(),
                "but not once the duration is in");
        ok(Timers.emptyStart("open the settings app", "press", "Start", "Timer 00:00:00").isEmpty(),
                "and not for a goal that is not about a timer");
        ok(Timers.emptyStart("start a 7 minute timer", "swipe", "Start", "Timer 00:00:00").isEmpty(),
                "and only for a press");

        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("Timers.afterIntent(timerSeconds, showing, canSee)"),
                "the run asks what to say from the screen it just read, and whether it could read at all");
        ok(runner.contains("Timers.onScreen(timerSeconds)"), "and says so when the system path was unavailable");
        String clock = Files.readString(Path.of("app/src/main/java/com/freeslide/ClockTimer.java"),
                StandardCharsets.UTF_8);
        ok(clock.contains(".putExtra(AlarmClock.EXTRA_SKIP_UI, true)"),
                "the timer is started with no setup screen, whose last-used digits were read as the timer");
        ok(runner.contains("NotifSvc.live()"), "and the read-back includes the shade, where the timer posts its row");
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(actions.contains("Timers.emptyStart(goal, cmd, label, screenNow)"),
                "and the gate refuses the empty Start before it is dispatched");

        System.out.println("  ok    timer: the line matches the screen, and Start on an empty timer is refused");
        System.out.println("        " + checks + " checks");
    }
}
