import com.freeslide.Permission;
import com.freeslide.Timers;

/**
 * Done needs the timer to be running, and a screen sharing dialog needs to be a dialog.
 *
 * The 1.45.1 round: the digits were typed (00 07 00), Start was never pressed, and the run closed with "a 7 minute
 * timer is set and running" while Clock still showed the setup screen. The digits matching was treated as the timer
 * existing. A setup screen has a Start button and no countdown row; a running timer has a row and no Start.
 *
 * The same round blocked the delete row: the app announced a screen sharing dialog, the tester polled sixty seconds,
 * and no dialog was on the phone. The word "screen" alone was enough to call any system window a capture request.
 */
public class DoneNeedsRunningTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        String setup = "[text] 00 07 00 [button] \"Start\" [button] \"Cancel\"";
        ok(!Timers.problem("set a 7 minute timer", setup, 30).isEmpty(),
                "the digits typed but Start untouched is not a running timer");
        ok(Timers.problem("set a 7 minute timer", setup, 30).contains("Start"),
                "and the refusal names the button to press");

        String running = "[text] Timer for 7 minutes [text] 00 06 52 [button] \"Pause\" [button] \"Cancel\"";
        ok(Timers.problem("set a 7 minute timer", running, 68).isEmpty(),
                "a countdown row with the right value passes");
        ok(Timers.problem("set a 7 minute timer", "[text] 00 07 00", 20).isEmpty(),
                "digits with no button and no row are still accepted");

        ok(!Timers.problem("set a 7 minute timer", "7m Timer 04:59 1:07 -00:51", 120).isEmpty(),
                "an older 7m timer at 04:59 is not the timer just started");
        ok(!Timers.problem("set a 7 minute timer", "7m Timer 04:59 Expired", 20).isEmpty(),
                "an expired countdown is not the timer");
        ok(Permission.name("com.google.android.documentsui",
                java.util.Arrays.asList("[1] Downloads", "[2] Screen capture notes", "[3] cast.txt")).isEmpty(),
                "a file list is not a capture request");
        ok(!Permission.name("com.android.systemui",
                java.util.Arrays.asList("[1] Start recording or casting with Files?", "[2] Cancel", "[3] Start now"))
                .isEmpty(), "a real capture dialog still is");
        ok(Permission.fromWindow("com.android.systemui", "android.widget.FrameLayout",
                "Screen sharing is off", "").isEmpty(),
                "a system window that only mentions a screen is not a capture request");
        ok(!Permission.fromWindow("com.android.systemui", "android.app.AlertDialog",
                "Start recording or casting with app?", "Cancel / Start now").isEmpty(),
                "a real capture dialog is still recognised");
        ok(!Permission.fromWindow("com.android.systemui", "android.app.AlertDialog",
                "Screen casting", "Allow once").isEmpty(),
                "and the older wording still is");

        System.out.println("DoneNeedsRunningTest ok: " + checks + " checks");
    }
}
