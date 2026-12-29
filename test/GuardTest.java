import com.freeslide.Guard;

/**
 * The safety gate, checked in both languages it has to work in. A gate that only understands
 * English lets a phone set to Arabic send, pay and delete without ever asking.
 */
public final class GuardTest {

    private static int failed = 0;
    private static int passed = 0;

    public static void main(String[] args) {
        tokenCompare();
        asks("إرسال", "", "Arabic: send");
        asks("حذف الحساب", "", "Arabic: delete account");
        denies("ادفع الآن", "", "Arabic: pay now is refused, not asked");
        asks("إِرْسَال", "", "Arabic: send with diacritics");
        asks("ارسال", "", "Arabic: send written without hamza");
        asks("حذف", "", "Arabic: delete");
        asks("Delete", "", "English: bare delete");
        asks("Remove", "", "English: bare remove");
        asks("Delete account", "", "English: delete account");
        asks("Send", "", "English: send");
        denies("Pay", "", "English: pay is refused, not asked");
        ok("Notes", "com.example.notes", "a plain notes label is fine");
        ok("Settings", "com.example.notes", "settings in another app is fine");
        asks("Developer options", "com.android.settings", "a security setting inside Settings");
        // A coordinate tap is gated on what is at the point, and that label arrives as "#5 Delete account".
        asks("#5 Delete account", "", "a labelled element read off the screen for a coordinate tap");
        denies("#3 ادفع الآن", "", "the same, in Arabic, refused");
        // Enter in a chat field is a send; in a search field it is a search.
        asks("Message", "", "enter in a chat field");
        ok("Search", "", "enter in a search field is fine");
        // The one class the app refuses outright, and the classes it only asks about.
        denies("Buy now", "", "buy now is refused");
        denies("Place order", "", "place order is refused");
        denies("Confirm order", "", "confirm order is refused");
        denies("Send money", "", "send money is refused");
        denies("Subscribe", "", "subscribe is refused");
        denies("تحويل", "", "an Arabic transfer is refused");
        asks("Delete", "", "delete is asked about, not refused");
        ok("Install", "com.android.packageinstaller", "install is not a money control, so the ask comes from Policy");
        ok("Next", "", "next is not a money control");
        // The false positive that stopped a task on the phone: a Go arrow in the WebView Browser Tester.
        ok("Go", "com.android.webview.browsertester", "the WebView Browser Tester's Go arrow is not money");
        ok("", "com.android.webview.browsertester", "an unlabelled press in a browser is not money");
        ok("Load URL", "com.android.webview.browsertester", "the load-url button is not money");
        ok("price", "com.example.shop", "a link that says price is not money");
        ok("total", "com.example.shop", "a line that says total is not money");
        ok("Go", "com.example.bankapp", "a Go arrow inside a bank app is not a refusal either");
        ok("Search", "com.android.webview.browsertester", "search in a browser is not money");
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    /** Bug 10: the local API's token is compared without leaking its length or where it differs. */
    private static void tokenCompare() {
        check("a matching token is accepted", com.freeslide.Token.same("Bearer abc123", "Bearer abc123"),
                "same token accepted");
        check("a different token is refused", !com.freeslide.Token.same("Bearer abc124", "Bearer abc123"),
                "different token refused");
        check("a shorter token is refused", !com.freeslide.Token.same("Bearer abc12", "Bearer abc123"),
                "short token refused");
        check("an empty token is refused", !com.freeslide.Token.same("", "Bearer abc123"), "empty refused");
    }

    private static void asks(String label, String pkg, String what) {
        Guard.Decision d = Guard.check(label, pkg);
        check(what, d.verdict != Guard.Verdict.OK, "asked about (" + d.verdict + " " + d.category + ")");
    }

    private static void denies(String label, String pkg, String what) {
        Guard.Decision d = Guard.check(label, pkg);
        check(what, d.verdict == Guard.Verdict.DENY, "refused outright (" + d.verdict + " " + d.category + ")");
    }

    private static void ok(String label, String pkg, String what) {
        Guard.Decision d = Guard.check(label, pkg);
        check(what, d.verdict == Guard.Verdict.OK, "allowed through (" + d.verdict + ")");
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
