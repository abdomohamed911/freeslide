import com.freeslide.Endpoints;

/** Google's endpoint is decided by parsing the URL, never by finding its name inside it. */
public class EndpointsTest {

    static int failed = 0;

    static void check(String what, boolean want, String url) {
        boolean got = Endpoints.isGoogleDeveloperApi(url);
        if (got != want) {
            System.out.println("FAIL " + what + ": wanted " + want + " for " + url);
            failed++;
        } else {
            System.out.println("ok " + what + ": " + url);
        }
    }

    public static void main(String[] a) {
        check("the plain endpoint", true, "https://generativelanguage.googleapis.com/v1beta/openai");
        check("with a port 443", true, "https://generativelanguage.googleapis.com:443/v1beta");
        check("with a path", true, "https://generativelanguage.googleapis.com/v1beta/models/x:generateContent");
        check("upper case host", true, "https://GENERATIVELANGUAGE.GOOGLEAPIS.COM/v1beta");

        check("http is refused", false, "http://generativelanguage.googleapis.com/v1beta");
        check("a suffix domain is refused", false, "https://generativelanguage.googleapis.com.evil.example/v1beta");
        check("another suffix is refused", false, "https://generativelanguage.googleapis.com.attacker.test/v1beta");
        check("a prefix domain is refused", false, "https://notgenerativelanguage.googleapis.com/v1beta");
        check("the host in the path is refused", false, "https://proxy.example/generativelanguage.googleapis.com/v1beta");
        check("user-info trickery is refused", false, "https://generativelanguage.googleapis.com@evil.example/v1beta");
        check("user-info before the real host is refused", false, "https://user:pw@generativelanguage.googleapis.com/v1beta");
        check("another port is refused", false, "https://generativelanguage.googleapis.com:8443/v1beta");
        check("another host is refused", false, "https://openrouter.ai/api/v1");
        check("an empty string is refused", false, "");
        check("null is refused", false, null);
        check("a bare host with no scheme is refused", false, "generativelanguage.googleapis.com/v1beta");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
