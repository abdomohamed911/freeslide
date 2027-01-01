import java.util.ArrayList;
import java.util.List;

/**
 * A screen-capture consent prompt sat over the launcher for three and a half minutes while the run looked busy and
 * said nothing. A permission dialog is the owner's decision, and it is not progress.
 */
public class PermissionTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static List<String> labels(String... lines) {
        List<String> out = new ArrayList<>();
        for (String l : lines) out.add(l);
        return out;
    }

    public static void main(String[] a) {
        // The device's own dialog: "Do this? ALLOW ONCE / DENY" over the launcher.
        String capture = com.freeslide.Permission.name("com.android.systemui",
                labels("2. Do this?", "3. ALLOW ONCE", "4. DENY"));
        ok(capture.equals("sharing your screen"), "a screen-capture consent prompt is recognised");

        ok(com.freeslide.Permission.name("com.google.android.permissioncontroller",
                        labels("1. Allow Camera to take pictures and record video?", "2. While using the app", "3. Deny"))
                        .equals("a phone permission the app behind it is asking for"),
                "a camera prompt is recognised as a permission");
        ok(com.freeslide.Permission.name("com.android.settings", labels("1. Battery", "2. OK"))
                        .isEmpty(), "an ordinary screen is not a permission dialog");

        String said = com.freeslide.Permission.say(capture);
        ok(said.contains("sharing your screen"), "the owner is told which permission it is");
        ok(said.contains("your decision"), "he is told it is his to decide");
        ok(said.contains("not touching the screen"), "he is told the app is not pressing anything");
        ok(said.contains("if you deny it"), "both outcomes are stated up front");

        String refused = com.freeslide.Permission.refused(capture);
        ok(refused.startsWith("hard:"), "the model is refused while the dialog is up");
        ok(refused.contains("Do not press Allow or Deny"), "the model is told not to answer it for him");

        ok(com.freeslide.Permission.gaveUp(capture).contains("minutes"),
                "an unanswered dialog is ended by the ceiling in minutes, not by three looks");
        ok(!com.freeslide.Permission.say(capture).contains("Allow it for you"),
                "and the owner is never told the app will answer it");

        System.out.println("PermissionTest: " + checks + " checks ok");
    }
}
