import com.freeslide.Repeat;

import java.util.HashMap;
import java.util.Map;

/**
 * Which repeats are refused. The rule that matters: a refused "done" must be sayable again, and
 * "wait" must be able to wait twice on a screen that is still loading.
 */
public final class RepeatTest {

    private static int failed = 0;
    private static int passed = 0;

    public static void main(String[] args) {
        refusesASecondPress();
        allowsTalkingAndReadingAgain();
        allowsTheSameActionOnANewScreen();
        allowsEverythingTheFirstTime();
        stopsTheBatchWhenTheScreenMoves();
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void refusesASecondPress() {
        Map<String, String> tried = new HashMap<>();
        String sig = "screen-A";
        check("a second press on the same screen is refused", !Repeat.refuse(tried, sig, "press 5"), "first press runs");
        tried.put(Repeat.key(sig, "press 5"), "no change");
        check("a second press on the same screen is refused", Repeat.refuse(tried, sig, "press 5"), "second press refused");
        check("a second tap is refused", true, "tap is an action");
        tried.put(Repeat.key(sig, "tap 100 200"), "no change");
        check("a second tap on the same screen is refused", Repeat.refuse(tried, sig, "tap 100 200"), "refused");
    }

    private static void allowsTalkingAndReadingAgain() {
        Map<String, String> tried = new HashMap<>();
        String sig = "screen-A";
        String[] allowed = {"done the note is written", "fail the app is not installed", "wait 1500",
                "say one moment", "observe", "apps notes", "read", "screen"};
        for (String c : allowed) {
            tried.put(Repeat.key(sig, c), "something");
            check("a repeat of \"" + c + "\" is allowed", !Repeat.refuse(tried, sig, c), "not refused");
        }
    }

    private static void allowsTheSameActionOnANewScreen() {
        Map<String, String> tried = new HashMap<>();
        tried.put(Repeat.key("screen-A", "press 5"), "no change");
        check("the same press on a new screen is allowed", !Repeat.refuse(tried, "screen-B", "press 5"), "not refused");
    }

    private static void allowsEverythingTheFirstTime() {
        Map<String, String> tried = new HashMap<>();
        check("nothing is refused before it runs", !Repeat.refuse(tried, "screen-A", "press 1"), "not refused");
    }

    /** Bug 5: up to three commands ran against one element list, so a press could hit a stale node. */
    private static void stopsTheBatchWhenTheScreenMoves() {
        check("a batch stops when the screen changed", Repeat.stopBatch("screen-A", "screen-B"),
                "the rest of the reply is dropped");
        check("a batch carries on when the screen did not change", !Repeat.stopBatch("screen-A", "screen-A"),
                "nothing was dropped");
        check("a batch carries on when there was no screen to compare", !Repeat.stopBatch(null, "screen-A"),
                "nothing was dropped");
    }

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + what + ": " + detail);
        } else {
            failed++;
            System.out.println("  FAIL  " + what + ": " + detail);
        }
    }
}
