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

        String overlay = Files.readString(Path.of("app/src/main/java/com/freeslide/Overlay.java"),
                StandardCharsets.UTF_8);
        ok(overlay.contains("TYPE_ACCESSIBILITY_OVERLAY"), "the bar still uses the same window type");

        System.out.println("CursorLayerTest ok: " + checks + " checks");
    }
}
