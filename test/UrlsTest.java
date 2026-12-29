import com.freeslide.Urls;

/** HTTPS only, on the address asked for and on every redirect after it. */
public class UrlsTest {

    private static int passed = 0, failed = 0;

    private static void check(String what, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + what);
        } else {
            failed++;
            System.out.println("  FAIL  " + what);
        }
    }

    public static void main(String[] args) {
        System.out.println("-- UrlsTest");

        check("an https address is allowed", Urls.refuse("https://example.com/a?b=1") == null);
        check("an http address is refused", Urls.refuse("http://example.com") != null);
        check("and says why", Urls.refuse("http://example.com").contains("not HTTPS"));
        check("a javascript address is refused", Urls.refuse("javascript:alert(1)") != null);
        check("a file address is refused", Urls.refuse("file:///data/data/com.freeslide/x") != null);
        check("an empty address is refused", Urls.refuse("  ") != null);
        check("https with no host is refused", Urls.refuse("https://") != null);

        check("an absolute https redirect is followed",
                "https://other.example/x".equals(Urls.redirect("https://other.example/x", "https://a.example/p")));
        check("a redirect to http is not followed",
                Urls.redirect("http://a.example/p", "https://a.example/p") == null);
        check("a protocol-relative redirect becomes https",
                "https://cdn.example/x".equals(Urls.redirect("//cdn.example/x", "https://a.example/p")));
        check("a path redirect keeps the host",
                "https://a.example/next".equals(Urls.redirect("/next", "https://a.example/p?q=1")));
        check("a relative redirect keeps the folder",
                "https://a.example/b/c".equals(Urls.redirect("c", "https://a.example/b/d")));
        check("an empty redirect is not followed", Urls.redirect("", "https://a.example/p") == null);

        System.out.println();
        if (failed > 0) {
            System.out.println("UrlsTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("UrlsTest: " + passed + " passed, 0 failed");
    }
}
