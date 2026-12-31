import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The cursor was never drawn on the phone: the bar showed the plan and the exact point, Settings and Clock
 * reacted, and nothing appeared at the point. Cause: the pointer's window was built from the application
 * context, and TYPE_ACCESSIBILITY_OVERLAY can only be added by the accessibility service, so addView threw
 * and the throw was caught. This check fails if the layer goes back to the application context.
 */
public class CursorLayerTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String src = Files.readString(Path.of("app/src/main/java/com/freeslide/Cursor.java"),
                StandardCharsets.UTF_8);
        ok(!src.contains("wm = (WindowManager) app.getSystemService"),
                "the layer is not built from the application context");
        ok(src.contains("TYPE_ACCESSIBILITY_OVERLAY"), "it is still an accessibility overlay");
        ok(src.contains("Screen.I"), "it takes the window from the accessibility service");
        ok(src.contains("private WindowManager wm()"), "the window manager is read when it is needed");
        ok(src.contains("if (svc == null) return null;"), "with no service there is no layer, not a crash");
        ok(src.contains("w.addView(view, params())"), "it is added through the service's own window manager");
        ok(src.contains("cursor: the layer could not be added"), "a refusal is still recorded");
        ok(src.contains("cursor: the pointer layer is up"), "an add is recorded too, so the journal can tell them apart");
        ok(src.contains("cursor: no accessibility service"), "a missing service is recorded, not silent");
        // A window cannot be added from the agent thread, and that is the other way this layer never appeared.
        ok(src.contains("private boolean onMain()"), "the layer knows which thread it is on");
        ok(src.contains("main.post(this::show)"), "adding the layer is posted to the main thread");
        ok(src.contains("main.postDelayed(dwell, DWELL_MS)"), "the pointer stays for a moment after the action");
        ok(src.contains("DWELL_MS = 1400"), "that moment is long enough to see");
        ok(src.contains("c.drawCircle(0, 0, 9f, arrow)"), "there is a dot at the point, not only a small arrow");

        String overlay = Files.readString(Path.of("app/src/main/java/com/freeslide/Overlay.java"),
                StandardCharsets.UTF_8);
        ok(overlay.contains("TYPE_ACCESSIBILITY_OVERLAY"), "the bar still uses the same window type");

        System.out.println("CursorLayerTest ok: " + checks + " checks");
    }
}
