import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 1.44.43 crashed on every resume after a mid-run kill: "Unable to resume activity ... IllegalStateException: The
 * specified child already has a parent" from renderTaskCard. The stop button had been kept across renders so a tap
 * could not be lost, and a kept button was then added to a new row while it still belonged to the old one.
 */
public class CardRowTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);

        ok(main.contains("private LinearLayout cardRow;"), "the row is kept with its buttons");
        ok(main.contains("cardRow.addView(cardPause);"), "the buttons are added to the kept row once");
        ok(main.contains("((android.view.ViewGroup) cardRow.getParent()).removeView(cardRow);"),
                "the kept row is taken out of its old parent before it is added again");
        ok(!main.contains("row.addView(pauseBtn);"), "no render path adds a kept button to a fresh row");
        ok(main.contains("taskCard.addView(row);"), "and the row is what the card is given");

        System.out.println("CardRowTest ok: " + checks + " checks");
    }
}
