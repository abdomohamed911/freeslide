import com.freeslide.ModelSheet;
import java.util.Arrays;
import java.util.List;

/** Only configured models, marked honestly. */
public class ModelSheetTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        List<ModelSheet.Row> rows = ModelSheet.rows(
                Arrays.asList("gemini-2.5-flash", "z-ai/glm-5.3:free", "gemini-2.5-flash", "  "),
                "z-ai/glm-5.3:free");
        ok(rows.size() == 2, "duplicates and blanks are dropped");
        ok(rows.get(0).model.equals("gemini-2.5-flash"), "the chain's order is kept");
        ok(!rows.get(0).current, "the first is not the current one");
        ok(rows.get(1).current, "the current one is marked");
        // The note has to be the price rule's own answer, whatever that answer is for this id.
        if (com.freeslide.Prices.isFreeId("z-ai/glm-5.3:free")) {
            ok(rows.get(1).note.equals("free"), "a model the price rules call free says free");
        } else {
            ok(rows.get(1).note.contains("unknown") || rows.get(1).note.contains("paid"),
                    "a model the rules do not call free does not say free: " + rows.get(1).note);
        }
        ok(!rows.get(0).note.isEmpty(), "every row has a note");
        ok(ModelSheet.rows(null, "x").isEmpty(), "no chain, no rows");
        ok(ModelSheet.rows(Arrays.asList(), "x").isEmpty(), "an empty chain, no rows");

        ok(ModelSheet.note("").equals("no model"), "an empty id is not a model");
        ok(ModelSheet.note("something-nobody-priced").contains("unknown"),
                "a model the rules do not know is unknown, never free");
        ok(ModelSheet.header().contains("set up for"), "the header says what the list is");
        ok(ModelSheet.rows(Arrays.asList("a", "b"), "").get(0).current == false,
                "with nothing in use, nothing is marked");

        System.out.println("ModelSheetTest ok: " + checks + " checks");
    }
}
