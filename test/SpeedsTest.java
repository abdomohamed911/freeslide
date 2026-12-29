import com.freeslide.Speeds;

/** The one thing a speed setting is allowed to change. */
public class SpeedsTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        check("deliberate is the slow one", Speeds.approachMs(Speeds.DELIBERATE) == 500,
                "" + Speeds.approachMs(Speeds.DELIBERATE));
        check("balanced is the middle one", Speeds.approachMs(Speeds.BALANCED) == 220,
                "" + Speeds.approachMs(Speeds.BALANCED));
        check("fast is the quick one", Speeds.approachMs(Speeds.FAST) == 80,
                "" + Speeds.approachMs(Speeds.FAST));
        check("an unknown speed is balanced rather than instant",
                Speeds.approachMs(99) == Speeds.approachMs(Speeds.BALANCED), "" + Speeds.approachMs(99));
        check("the names are the three he asked for",
                Speeds.label(Speeds.DELIBERATE).equals("Deliberate")
                        && Speeds.label(Speeds.BALANCED).equals("Balanced")
                        && Speeds.label(Speeds.FAST).equals("Fast"), Speeds.label(1));
        check("pressing the row cycles through all three",
                Speeds.next(Speeds.DELIBERATE) == Speeds.BALANCED
                        && Speeds.next(Speeds.BALANCED) == Speeds.FAST
                        && Speeds.next(Speeds.FAST) == Speeds.DELIBERATE, "cycle broken");
        check("the row says what it changes and what it does not",
                Speeds.line(Speeds.BALANCED).contains("220")
                        && Speeds.line(Speeds.BALANCED).contains("nothing else"), Speeds.line(1));

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
