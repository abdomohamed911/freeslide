import com.freeslide.Suggestions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Suggestions are the owner's own past goals, or nothing at all. */
public class SuggestionsTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Suggestions.from(null, "").isEmpty(), "no history means no cards");
        ok(Suggestions.from(new ArrayList<>(), "").isEmpty(), "an empty history means no cards");

        List<String> past = Arrays.asList("open Google and search for Barcelona",
                "turn on the torch", "check my battery", "turn on the torch", "  ");
        List<String> got = Suggestions.from(past, "");
        ok(got.size() == 3, "at most three cards");
        ok(got.get(0).equals("open Google and search for Barcelona"), "newest first");
        ok(got.get(1).equals("turn on the torch"), "in the order they were used");
        ok(got.get(2).equals("check my battery"), "with duplicates and blanks dropped");

        // What is already typed is not offered back.
        List<String> without = Suggestions.from(past, "turn on the torch");
        ok(!without.contains("turn on the torch"), "the goal already in the box is not suggested");
        ok(without.get(0).equals("open Google and search for Barcelona"), "the rest keep their order");

        // A long goal is trimmed for the card, not dropped.
        String longGoal = "a".repeat(200);
        List<String> one = Suggestions.from(Arrays.asList(longGoal), "");
        ok(one.size() == 1 && one.get(0).length() == 121, "a long goal is trimmed to fit a card");

        // Two goals that differ only in case are one card, because they are the same request.
        List<String> cased = Suggestions.from(Arrays.asList("Open Settings", "open settings"), "");
        ok(cased.size() == 1, "the same goal in different case is one card");

        System.out.println("SuggestionsTest ok: " + checks + " checks");
    }
}
