import com.freeslide.DrawerList;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The drawer's chat list on a fresh install.
 *
 * The failure this guards: a drawer with no chats shows a blank area under "Chats", which reads as a
 * list that failed to load, or, worse, a row that was never created. The expected result is one line
 * that says there are no chats yet, and no rows, until a chat exists.
 *
 * The second half reads MainActivity, because a line nobody draws is no better than no line: the
 * activity has to ask this class before it builds any row.
 */
public class DrawerTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        ok(DrawerList.emptyLine(0).equals(DrawerList.EMPTY), "with no chats, the drawer has one line to show");
        ok(!DrawerList.EMPTY.trim().isEmpty(), "that line is not empty");
        ok(DrawerList.EMPTY.length() <= 90, "that line is short enough for one line in the drawer ("
                + DrawerList.EMPTY.length() + " chars)");
        ok(DrawerList.emptyLine(0).toLowerCase().contains("no chats"),
                "that line says there are no chats, in words: " + DrawerList.EMPTY);
        ok(DrawerList.emptyLine(1).isEmpty(), "with one chat there is no empty line");
        ok(DrawerList.emptyLine(9).isEmpty(), "with many chats there is no empty line");
        ok(!DrawerList.hasRows(0) && DrawerList.hasRows(1), "hasRows agrees with the count");

        String activity = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(activity.contains("DrawerList.emptyLine("),
                "MainActivity asks DrawerList for the empty line, so the line is drawn and not only defined");
        ok(activity.contains("DrawerList.hasRows("),
                "MainActivity checks hasRows before building rows, so no row is invented for a chat that is not there");

        System.out.println("  ok    the drawer's chat list: one line at zero chats, no line above zero, and MainActivity draws it");
        System.out.println("        " + checks + " checks");
    }
}
