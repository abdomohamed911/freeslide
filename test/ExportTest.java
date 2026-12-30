import com.freeslide.Export;
import java.util.Arrays;
import java.util.List;

/** The export carries counts, and the scrub is checked rather than promised. */
public class ExportTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String recap = Export.recap("1.43.9", 12, 7, 3, 2, 4, 5);
        ok(recap.contains("Runs: 12"), "the recap carries the run count");
        ok(recap.contains("Finished: 7"), "and what finished");
        ok(!recap.contains("google"), "and no goal text of any kind");
        ok(recap.contains("No goals, no screen text, no keys"), "it says what it leaves out");

        // The scrub takes out what must never leave the phone.
        ok(Export.line("open google and search for barcelona").equals("open google and search for barcelona"),
                "an ordinary line is left alone");
        ok(Export.line("api key: AIzaSyD-1234567890abcdef").contains("[key removed]")
                || Export.line("api key: AIzaSyD-1234567890abcdef").contains("[removed]"),
                "a key is removed");
        ok(!Export.line("sk-abcdefghijklmnop").contains("abcdefghijklmnop"), "an sk- key is removed");
        ok(Export.line("mail me at sam@example.com").contains("[email removed]"), "an email is removed");
        ok(Export.line("call +20 127 619 5882").contains("[number removed]"), "a phone number is removed");
        ok(Export.line("wrote /data/user/0/com.freeslide/files/journal.txt").contains("[path removed]"),
                "a path that names him is removed");
        ok(Export.line(null).isEmpty(), "a null line is nothing");

        String log = Export.log(Arrays.asList(
                "step 1: open com.android.chrome",
                "key: AIzaSyD-1234567890abcdef",
                "step 2: press 3",
                "mail sam@example.com"), 10);
        ok(!log.contains("AIzaSyD"), "the log carries no key");
        ok(!log.contains("sam@example.com"), "and no address");
        ok(log.contains("step 1"), "but keeps the steps");
        ok(log.contains("Sensitive values are removed"), "and says so");

        ok(Export.log(Arrays.asList("a", "b", "c"), 2).contains("c"), "keep takes the newest lines");
        ok(!Export.log(Arrays.asList("a", "b", "c"), 2).contains("step"), "and only those");

        // The last check refuses rather than shipping something private.
        try {
            Export.check(recap, Arrays.asList("google"));
            ok(true, "a clean recap passes");
        } catch (Export.NotShareable e) {
            ok(false, "a clean recap should pass");
        }
        try {
            Export.check("open google now", Arrays.asList("google"));
            ok(false, "a text holding the goal must be refused");
        } catch (Export.NotShareable e) {
            ok(e.what.contains("private"), "and it says why");
        }
        try {
            Export.check("token sk-abcdefghijklmnop", null);
            ok(false, "a text holding a key must be refused");
        } catch (Export.NotShareable e) {
            ok(e.what.contains("key"), "and it names the key");
        }
        try {
            Export.check("   ", null);
            ok(false, "nothing to share is refused");
        } catch (Export.NotShareable e) {
            ok(true, "empty text is refused");
        }

        System.out.println("ExportTest ok: " + checks + " checks");
    }
}
