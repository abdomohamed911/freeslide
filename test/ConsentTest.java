import com.freeslide.Approval;
import com.freeslide.Consent;
import com.freeslide.Front;
import com.freeslide.Outcome;

/**
 * The bug that stopped his task, and the rules that come out of it.
 *
 * Every case here is a thing his phone did or could do: a chat bubble read as an OK button because the
 * word "looks" contains "ok", an app reported as opened while it was not in front, a consent button
 * pressed without a question, an approval that outlived its screen, and the same dead tap tried again.
 */
public class ConsentTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        // 1. "ok" inside a sentence is not a button called OK.
        check("a sentence that contains 'looks' is not an OK button",
                !Consent.ok("It looks like you are asking for permission"), "matched");
        check("a chat bubble mentioning a book is not an OK button",
                !Consent.ok("I booked the table for you"), "matched");
        check("a real OK button is an OK button", Consent.ok("OK"), "not matched");
        check("a real Okay button is an OK button", Consent.ok("Okay"), "not matched");
        check("an OK with a full stop is still OK", Consent.ok("OK."), "not matched");
        check("an Arabic OK is an OK button", Consent.ok("حسنا"), "not matched");
        check("an empty label is not OK", !Consent.ok(""), "matched");
        check("a long sentence starting with OK is not a button",
                !Consent.ok("OK so what I need is the wifi"), "matched");

        // 2. Consent and permission buttons are never pressed without a question.
        for (String label : new String[]{"Allow", "Agree", "I agree", "Turn on", "Continue", "Accept",
                "Got it", "السماح", "موافق"}) {
            check("\"" + label + "\" needs approval", Consent.needsApproval(label), "no approval");
        }
        // Declining grants nothing, so it is not a consent question: pressing it cannot give an app more.
        check("a decline does not need approval", !Consent.needsApproval("Not now"), "asked");
        check("deny does not need approval", !Consent.needsApproval("Don't allow"), "asked");
        check("an ordinary control does not need approval", !Consent.needsApproval("Wi-Fi"), "asked");
        check("a sentence is not a consent button", !Consent.needsApproval("It looks like you are asking"), "asked");

        // 3. An app is open only when it is in front.
        check("the package in front is the one that opened",
                Front.there("com.android.chrome", "com.android.chrome"), "not there");
        check("a sub-package counts as the app",
                Front.there("com.android.chrome", "com.android.chrome.browser"), "not there");
        check("a different app in front is not the one that opened",
                !Front.there("com.android.chrome", "com.freeslide"), "there");
        check("an empty foreground is not the app", !Front.there("com.android.chrome", ""), "there");
        check("this app's own screen is recognised", Front.own("com.freeslide", "com.freeslide"), "not own");
        check("another app is not our own screen", !Front.own("com.android.chrome", "com.freeslide"), "own");

        // 4. A gesture is not progress: "opened but the screen is still X" is not a success.
        Outcome.Kind k = Outcome.classify("opened com.android.chrome but the screen is still com.freeslide");
        check("an open that did not reach the app is not a success", k != Outcome.Kind.SUCCESS, k + "");
        check("an open that did reach the app is a success",
                Outcome.classify("opened com.android.chrome") == Outcome.Kind.SUCCESS,
                Outcome.classify("opened com.android.chrome") + "");

        // 5. An approval belongs to the screen and the task it was asked on.
        String screen = "abc:3";
        String task = "chat|goal";
        long now = 1_000_000L;
        check("a fresh approval on the same screen is valid",
                Approval.valid(screen, screen, task, task, now, now + 1000, 60_000), "expired");
        check("an approval expires when the screen changes",
                !Approval.valid(screen, "abc:4", task, task, now, now + 1000, 60_000), "valid");
        check("an approval expires when the task changes",
                !Approval.valid(screen, screen, task, "chat|other", now, now + 1000, 60_000), "valid");
        check("an approval expires with age",
                !Approval.valid(screen, screen, task, task, now, now + 60_001, 60_000), "valid");
        check("an approval with no screen is never valid",
                !Approval.valid("", "", task, task, now, now, 60_000), "valid");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
