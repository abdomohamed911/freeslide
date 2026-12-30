import com.freeslide.Recap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Every card is a real number, and a zero is not a card. */
public class RecapTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Recap.cards(0, 0, 0, 0, 0, 0).isEmpty(), "no history means no cards at all");

        List<Recap.Card> all = Recap.cards(12, 7, 3, 2, 4, 5);
        ok(all.size() == 6, "six cards when all six numbers exist");
        ok(all.get(0).value.equals("12") && all.get(0).label.equals("runs"), "the first card is the runs");
        ok(all.get(1).label.equals("finished"), "then what finished");
        ok(all.get(5).label.equals("lessons"), "and the lessons last");

        List<Recap.Card> fewer = Recap.cards(3, 0, 0, 0, 1, 0);
        ok(fewer.size() == 2, "only the cards with a real number");
        ok(fewer.get(0).label.equals("runs") && fewer.get(1).label.equals("day"), "and a single day is singular");

        ok(Recap.cards(1, 1, 0, 0, 1, 1).get(0).label.equals("run"), "one run is singular");
        ok(Recap.cards(1, 1, 0, 0, 1, 1).get(3).label.equals("lesson"), "one lesson is singular");

        ok(Recap.fact(0, 0).contains("No runs yet"), "no runs says so plainly");
        ok(Recap.fact(1, 1).contains("a single day"), "one day is said as one day");
        ok(Recap.fact(10, 3).contains("10 tasks") && Recap.fact(10, 3).contains("3 days"), "the fact carries the real numbers");

        ok(Recap.countOutcome(Arrays.asList("done: opened Chrome", "stopped: no progress", "done"), "done") == 2,
                "outcomes are counted by their own word");
        ok(Recap.countOutcome(Arrays.asList("Done: x", "DONE"), "done") == 2, "without regard to case");
        ok(Recap.countOutcome(new ArrayList<>(), "done") == 0, "no runs, no count");
        ok(Recap.countOutcome(null, "done") == 0, "no list, no count");

        List<Long> times = Arrays.asList(1_700_000_000_000L, 1_700_000_000_000L + 3600_000L,
                1_700_100_000_000L);
        ok(Recap.distinctDays(times) == 2, "two runs on one day and one on another is two days");
        ok(Recap.distinctDays(new ArrayList<>()) == 0, "no times, no days");
        ok(Recap.distinctDays(null) == 0, "no list, no days");

        System.out.println("RecapTest ok: " + checks + " checks");
    }
}
