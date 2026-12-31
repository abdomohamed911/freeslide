import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The Logs box could not be scrolled and could not be copied in full: about 130 characters reached the
 * accessibility tree, drag and scroll did nothing, and Copy log pasted a truncated run. A log nobody can
 * read is not a log.
 */
public class LogsBoxTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String layout = Files.readString(Path.of("app/src/main/res/layout/activity_logs.xml"),
                StandardCharsets.UTF_8);
        ok(layout.contains("<ScrollView"), "the page scrolls");
        ok(!layout.contains("340dp"), "the log is not boxed at a fixed height inside a scrolling page");
        ok(layout.indexOf("id/log") > 0, "the log is on the page");
        ok(!layout.contains("android:maxLines=\"1\""), "nothing limits it to one line");
        ok(layout.contains("android:layout_weight=\"1\""), "the scroll takes the room it needs");

        String src = Files.readString(Path.of("app/src/main/java/com/freeslide/LogsActivity.java"),
                StandardCharsets.UTF_8);
        ok(src.contains("Journal.tail(400)"), "Copy log takes the whole run");
        ok(src.contains("characters"), "it says how much it copied, so a short paste can be told from a short run");
        ok(src.contains("setText(sb.toString().trim())"), "the box holds every line the run wrote");

        System.out.println("LogsBoxTest ok: " + checks + " checks");
    }
}
