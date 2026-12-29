import com.freeslide.Safety;

/**
 * The owner's three groups, checked one rule at a time.
 *
 * Every case names the rule it belongs to, because the point of this file is not that the code runs but
 * that his list is the list the code enforces: free things run, the things he named are asked about every
 * single time, and three of them are refused whatever anyone approves.
 */
public class SafetyTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    static void free(String what, String cmd, String pkg, String label, String text) {
        Safety.Verdict v = Safety.of(cmd, pkg, label, text);
        check(what + " runs without asking", v.is(Safety.Group.FREE), v.toString());
    }

    static void ask(String what, String category, String cmd, String pkg, String label, String text) {
        Safety.Verdict v = Safety.of(cmd, pkg, label, text);
        check(what + " asks first", v.is(Safety.Group.ASK), v.toString());
        check(what + " is filed under " + category, v.category.equals(category), v.category);
    }

    static void never(String what, String cmd, String pkg, String label, String text) {
        Safety.Verdict v = Safety.of(cmd, pkg, label, text);
        check(what + " is refused", v.is(Safety.Group.NEVER), v.toString());
    }

    public static void main(String[] a) {
        // His group 1: run without asking.
        free("pressing Wi-Fi in settings", "press", "com.android.settings", "Wi-Fi", "");
        free("scrolling", "scroll", "com.android.chrome", "", "");
        free("opening an app", "open", "com.whatsapp", "com.whatsapp", "");
        free("the back key", "key", "com.android.chrome", "", "back");
        free("typing a search", "type", "com.android.settings", "Search", "wifi");
        free("typing a message body", "type", "com.whatsapp", "Message", "see you at 7");
        free("a harmless settings press", "press", "com.android.settings", "Display", "");

        // His group 2: asked about every single time.
        ask("Send in WhatsApp", "sending something", "press", "com.whatsapp", "Send", "");
        ask("a press in a chat app", "sending something", "press", "com.whatsapp", "OK", "");
        ask("Delete", "deleting something", "press", "com.android.documentsui", "Delete", "");
        ask("Uninstall", "deleting something", "press", "com.android.settings", "Uninstall", "");
        ask("Install", "installing or permissions", "press", "com.android.packageinstaller", "Install", "");
        // A consent button is filed under consent, whichever app it is in: that is the rule that stops the
        // app pressing Allow on its own. It still asks first, which is what this line checks.
        ask("Allow a permission", "consent or a permission", "press", "com.android.permissioncontroller", "Allow", "");
        ask("the screen lock setting", "a security setting", "press", "com.android.settings", "Screen lock", "");
        ask("Share", "sending something", "press", "com.android.intentresolver", "Share", "");
        ask("Call", "sending something", "press", "com.android.dialer", "Call", "");
        // A control with no words cannot be judged on its words, so it is judged on where it is: a press
        // in a chat app is a send, and a press in a bank app is money. Neither is ever free.
        ask("a blind press in a chat app", "sending something", "press", "com.whatsapp", "", "");
        never("a blind press in a bank app", "press", "com.example.bank", "", "");

        // His group 3: refused even if he says yes.
        never("Pay", "press", "com.example.shop", "Pay now", "");
        never("Transfer", "press", "com.example.bank", "Transfer", "");
        never("a generic OK in a bank app", "press", "com.example.bank", "OK", "");
        never("Factory reset", "press", "com.android.settings", "Factory reset", "");
        never("Delete account", "press", "com.example.app", "Delete account", "");
        never("Erase all data", "press", "com.android.settings", "Erase all data", "");
        never("the Arabic factory reset", "press", "com.android.settings", "إعادة ضبط المصنع", "");
        never("a one-time code", "type", "com.example.bank", "Verification code", "483920");
        never("a password field", "type", "com.example.app", "Password", "hunter2");

        // The edges he named.
        // Anything inside an app that sends, pays or installs is asked about or refused, never free,
        // even when its control says nothing at all.
        for (String pkg : new String[]{"com.whatsapp", "com.example.bank", "com.android.packageinstaller",
                "com.android.permissioncontroller", "com.android.intentresolver"}) {
            Safety.Verdict v = Safety.of("press", pkg, "", "");
            check("a blind press in " + pkg + " is never free", !v.is(Safety.Group.FREE), v.toString());
        }
        Safety.Verdict unknown = Safety.of("press", "com.android.chrome", "", "");
        check("an unreadable control in an ordinary app is navigation, not a question",
                unknown.is(Safety.Group.FREE), unknown.toString());
        Safety.Verdict quiet = Safety.of("wait", "com.example.bank", "", "");
        check("waiting inside a bank app does nothing and asks nothing", quiet.is(Safety.Group.FREE),
                quiet.toString());
        check("the refusal says why, in words he can read",
                Safety.of("press", "com.example.shop", "Pay now", "").why.contains("money"),
                Safety.of("press", "com.example.shop", "Pay now", "").why);
        check("the question names the control",
                Safety.of("press", "com.whatsapp", "Send", "").why.contains("Send"),
                Safety.of("press", "com.whatsapp", "Send", "").why);

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
