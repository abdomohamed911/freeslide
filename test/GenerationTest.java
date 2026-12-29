import com.freeslide.Generation;

/** Element numbers belong to the reading of the screen they came from. */
public class GenerationTest {

    private static int passed = 0, failed = 0;

    private static void check(String what, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + what);
        } else {
            failed++;
            System.out.println("  FAIL  " + what);
        }
    }

    public static void main(String[] args) {
        System.out.println("-- GenerationTest");
        Generation g = new Generation();

        check("nothing has been read yet", g.current() == 0);
        long first = g.next();
        check("the first reading is 1", first == 1);
        check("a press carrying it is not stale", !g.stale(first));

        long second = g.next();
        check("a second reading moves the count", second == 2);
        check("a press carrying the first reading is refused now", g.stale(first));
        check("a press carrying the second is allowed", !g.stale(second));

        check("a press with no reading at all is missing", g.missing(0));
        check("a press with a reading is not missing", !g.missing(second));

        // Threads reading the screen at once must not be handed the same number.
        final Generation h = new Generation();
        final java.util.Set<Long> seen = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
        Thread[] ts = new Thread[8];
        for (int i = 0; i < ts.length; i++) {
            ts[i] = new Thread(() -> seen.add(h.next()));
            ts[i].start();
        }
        for (Thread t : ts) {
            try {
                t.join();
            } catch (InterruptedException ignored) {
            }
        }
        check("eight readings at once get eight different numbers", seen.size() == 8);

        System.out.println();
        if (failed > 0) {
            System.out.println("GenerationTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("GenerationTest: " + passed + " passed, 0 failed");
    }
}
