import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The main screen's controls are icons, not words.
 *
 * The failure this guards: the bar shows "☰", "Speak", "Live" and "Send" as text, and a glyph that a
 * screen reader reads as a character. Each control must be an ImageButton with its own description,
 * and the code must not put words back into them.
 */
public class IconButtonsTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        String xml = Files.readString(Path.of("app/src/main/res/layout/activity_main.xml"), StandardCharsets.UTF_8);
        for (String id : new String[]{"menu", "mic", "live", "send"}) {
            int at = xml.indexOf("android:id=\"@+id/" + id + "\"");
            ok(at > 0, id + " is in the layout");
            int start = xml.lastIndexOf('<', at);
            int end = xml.indexOf("/>", at);
            String block = xml.substring(start, end);
            ok(block.startsWith("<ImageButton"), id + " is an ImageButton");
            ok(block.contains("android:src=\"@drawable/ic_" + id + "\""), id + " draws its own icon");
            ok(block.contains("android:contentDescription=\""), id + " has a description for a screen reader");
            ok(!block.contains("android:text="), id + " carries no text");
        }
        ok(!xml.contains("android:text=\"☰\""), "the menu glyph is gone from the layout");
        ok(!xml.contains("android:text=\"Speak\""), "the word Speak is gone from the layout");
        ok(!xml.contains("android:text=\"Live\""), "the word Live is gone from the layout");
        ok(!xml.contains("android:text=\"Send\""), "the word Send is gone from the layout");

        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"), StandardCharsets.UTF_8);
        ok(!main.contains("mic.setText("), "the code never puts text back into the microphone button");
        ok(!main.contains("live.setText("), "nor into the live button");
        ok(!main.contains("send.setText("), "nor into send");
        ok(main.contains("mic.setContentDescription("), "the microphone's state is described instead");
        ok(main.contains("live.setContentDescription("), "and the live button's state too");

        for (String icon : new String[]{"ic_menu", "ic_mic", "ic_live", "ic_send"}) {
            Path p = Path.of("app/src/main/res/drawable/" + icon + ".xml");
            ok(Files.exists(p), icon + " exists");
            String svg = Files.readString(p, StandardCharsets.UTF_8);
            ok(svg.contains("<vector"), icon + " is a vector, so it scales without a bitmap");
            ok(!svg.matches("(?s).*#[0-9A-Fa-f]{6}.*"), icon + " uses the palette, not a colour literal");
        }

        System.out.println("  ok    icon buttons: menu, mic, live and send are ImageButtons with descriptions and no text");
        System.out.println("        " + checks + " checks");
    }
}
