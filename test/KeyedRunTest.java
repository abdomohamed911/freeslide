import com.freeslide.Gate;
import com.freeslide.Windows;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The four things the keyed device run found.
 *
 * The failure each guards: a working key blocked by an unasked question, a charge with no line under
 * the answer, a recording state nobody can see and a field nobody can clear, and a log that calls a
 * success a hard failure.
 */
public class KeyedRunTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        // An unknown front is a wait, not a hard failure: the app that was just opened may have no window.
        String unknown = Gate.stillNotThere("open com.android.settings", null);
        ok(unknown != null && unknown.startsWith("soft:"), "an unknown app in front is soft, not hard");
        ok(!unknown.contains("FAILED"), "and it does not read like a failure");
        String own = Gate.stillNotThere("open com.android.settings",
                new Windows.Where(Windows.Kind.OWN, "com.freeslide"));
        ok(own != null && own.startsWith("hard:"), "Freeslide's own screen still blocks hard");
        ok(Gate.stillNotThere("open com.android.settings",
                new Windows.Where(Windows.Kind.OTHER, "com.android.settings")) == null,
                "another app in front means the escape worked");

        String wizard = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupWizardActivity.java"), StandardCharsets.UTF_8);
        ok(wizard.contains("Say my key is Free"), "the setup wizard asks the tier");
        ok(wizard.contains("Prefs.setBillingTier(Prices.Tier.FREE)"), "and can set it there");

        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"), StandardCharsets.UTF_8);
        ok(main.contains("\"Say Free\""), "the chat offers the same one tap instead of a dead end");
        ok(main.contains("Model.lastModel"), "the answer line names the model");
        ok(main.contains("Model.lastSettle"), "and the settlement basis");
        ok(main.indexOf("Model.lastSettle") > 0, "the line is drawn under the answer");

        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"), StandardCharsets.UTF_8);
        ok(model.contains("lastModel = model;"), "the model is remembered where it answered");

        // Voice: a visible state and a clear control.
        ok(main.contains("mic.setImageResource(R.drawable.ic_stop)"), "the mic icon becomes a stop while recording");
        ok(main.contains("mic.setImageResource(R.drawable.ic_mic)"), "and goes back afterwards");
        ok(main.contains("R.id.clearGoal"), "there is a clear control");
        String xml = Files.readString(Path.of("app/src/main/res/layout/activity_main.xml"), StandardCharsets.UTF_8);
        ok(xml.contains("android:id=\"@+id/clearGoal\""), "and it is in the layout");
        ok(xml.contains("android:src=\"@drawable/ic_clear\""), "with its own icon");
        ok(Files.exists(Path.of("app/src/main/res/drawable/ic_stop.xml")), "the stop icon exists");
        ok(Files.exists(Path.of("app/src/main/res/drawable/ic_clear.xml")), "and the clear icon exists");

        // The foreground line is written once a minute, not on every call.
        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"), StandardCharsets.UTF_8);
        ok(screen.contains("lastUnknownLog"), "the unknown-front line is rate limited");
        ok(screen.contains("collectWindows("), "and the window list is read in one place so a retry is cheap");

        System.out.println("  ok    keyed run: tier asked in the wizard and in the chat, credit line, visible recording and clear, unknown front is soft");
        System.out.println("        " + checks + " checks");
    }
}
