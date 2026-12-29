import com.freeslide.Target;
import java.util.Arrays;
import java.util.List;

public class TargetTest {
    static int failed = 0;

    static void is(String what, int want, List<String> labels, String name) {
        int got = Target.pick(labels, name);
        if (got != want) {
            System.out.println("FAIL " + what + ": wanted " + want + ", got " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        List<String> screen = Arrays.asList(
                "#1 Search", "#2 Search settings", "#3 Continue", "#4 Back");
        is("an exact name wins over a longer one", 1, screen, "Search");
        is("a prefix match with one hit", 3, screen, "Cont");
        is("nothing matches", Target.NONE, screen, "Delete");
        is("two contains and no exact is ambiguous", Target.AMBIGUOUS,
                Arrays.asList("#1 Search", "#2 Search settings"), "sear");
        is("two exact matches are ambiguous", Target.AMBIGUOUS,
                Arrays.asList("#1 Send", "#2 Send"), "Send");
        is("the number prefix is ignored", 2, Arrays.asList("#1 Back", "#2 Send"), "Send");
        is("case does not matter", 2, Arrays.asList("#1 Back", "#2 Send"), "send");
        is("an empty name picks nothing", Target.NONE, screen, "  ");
        is("a null name picks nothing", Target.NONE, screen, null);
        is("a null list picks nothing", Target.NONE, null, "Search");
        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
