import com.freeslide.Windows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Which app is in front: the window, not the last event. */
public class WindowsTest {
    static int failed = 0;
    static final String OWN = "com.freeslide";

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        // Our own overlay reports a window and events. It is never the app in front.
        List<Windows.Win> overlayFirst = new ArrayList<>(Arrays.asList(
                new Windows.Win(Windows.TYPE_ACCESSIBILITY_OVERLAY, true, true, OWN),
                new Windows.Win(Windows.TYPE_APPLICATION, true, true, "com.android.chrome")));
        check("our overlay does not become the app in front",
                Windows.pick(overlayFirst, OWN, OWN).equals("com.android.chrome"),
                Windows.pick(overlayFirst, OWN, OWN));

        List<Windows.Win> system = Arrays.asList(
                new Windows.Win(Windows.TYPE_SYSTEM, true, true, "com.android.systemui"),
                new Windows.Win(Windows.TYPE_APPLICATION, true, true, "com.android.settings"));
        check("a system window does not become the app in front",
                Windows.pick(system, OWN, "").equals("com.android.settings"), Windows.pick(system, OWN, ""));

        List<Windows.Win> keyboard = Arrays.asList(
                new Windows.Win(Windows.TYPE_INPUT_METHOD, true, true, "com.google.android.inputmethod"),
                new Windows.Win(Windows.TYPE_APPLICATION, true, false, "com.android.chrome"));
        check("the keyboard does not become the app in front",
                Windows.pick(keyboard, OWN, "").equals("com.android.chrome"), Windows.pick(keyboard, OWN, ""));

        List<Windows.Win> inactive = Arrays.asList(
                new Windows.Win(Windows.TYPE_APPLICATION, false, false, "com.example.old"));
        check("an inactive app window is not the app in front",
                Windows.pick(inactive, OWN, "com.android.chrome").equals("com.android.chrome"),
                Windows.pick(inactive, OWN, "com.android.chrome"));

        check("with nothing to go on and our own last app, the answer is unknown",
                Windows.pick(new ArrayList<>(), OWN, OWN).isEmpty(), Windows.pick(new ArrayList<>(), OWN, OWN));
        check("with nothing to go on and a real last app, that app is the answer",
                Windows.pick(new ArrayList<>(), OWN, "com.android.chrome").equals("com.android.chrome"),
                Windows.pick(new ArrayList<>(), OWN, "com.android.chrome"));
        check("an empty window list and no last app is unknown",
                Windows.pick(null, OWN, "").isEmpty(), "not empty");
        check("a window with no package is skipped",
                Windows.pick(Arrays.asList(new Windows.Win(Windows.TYPE_APPLICATION, true, true, "")), OWN, "")
                        .isEmpty(), "not empty");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
