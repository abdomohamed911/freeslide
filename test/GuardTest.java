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
        asks("ادفع الآن", "", "Arabic: pay now");
        asks("إِرْسَال", "", "Arabic: send with diacritics");
        asks("ارسال", "", "Arabic: send written without hamza");
        asks("حذف", "", "Arabic: delete");
        asks("Delete", "", "English: bare delete");
        asks("Remove", "", "English: bare remove");
        asks("Delete account", "", "English: delete account");
        asks("Send", "", "English: send");
        asks("Pay", "", "English: pay");
        ok("Notes", "com.example.notes", "a plain notes label is fine");
        ok("Settings", "com.example.notes", "settings in another app is fine");
        asks("Developer options", "com.android.settings", "a security setting inside Settings");
        // A coordinate tap is gated on what is at the point, and that label arrives as "#5 Delete account".
        asks("#5 Delete account", "", "a labelled element read off the screen for a coordinate tap");
        asks("#3 ادفع الآن", "", "the same, in Arabic");
        // Enter in a chat field is a send; in a search field it is a search.
        asks("Message", "", "enter in a chat field");
        ok("Search", "", "enter in a search field is fine");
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
