import com.freeslide.Observe;
import com.freeslide.Observation;

import java.util.Arrays;

/**
 * The two rules about observations, tested without a phone.
 *
 * The first is the reason a step no longer re-reads a screen that has not changed: Android reports every
 * change, so no report means no change. The second is the reason a command built from an old list is
 * refused: it is checked against the list it came from, not against a counter that moves whenever
 * anything reads the screen.
 */
public class ObserveTest {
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
        // Nothing has happened since the last reading: the reading stands.
        check("a quiet screen is not read again", Observe.reuse(1000, 900, 2000), "reuse said no");
        check("an event after the reading means read again", !Observe.reuse(1000, 1500, 2000), "reuse said yes");
        check("no reading at all means read", !Observe.reuse(0, 0, 2000), "reuse said yes");
        check("an old reading is not reused however quiet it was",
                !Observe.reuse(1000, 1000, 1000 + Observe.REUSE_MS + 1), "reuse said yes");
        check("a reading exactly at the age limit still stands",
                Observe.reuse(1000, 1000, 1000 + Observe.REUSE_MS), "reuse said no");
        check("a clock that went backwards reads again", !Observe.reuse(2000, 1000, 1000), "reuse said yes");

        // The list a command came from.
        check("the same list is not outdated", !Observe.outdated("abc:3", "abc:3"), "outdated said yes");
        check("a different list is outdated", Observe.outdated("abc:3", "abc:4"), "outdated said no");
        check("no fingerprint at all is outdated", Observe.outdated("", "abc:3"), "outdated said no");

        // Which commands depend on a list.
        for (String cmd : new String[]{"press", "long", "tap", "swipe", "drag"}) {
            check(cmd + " is built from a list", Observe.fromList(cmd), "fromList said no");
        }
        for (String cmd : new String[]{"open", "scroll", "key", "type", "wait", "read", "say"}) {
            check(cmd + " is not built from a list", !Observe.fromList(cmd), "fromList said yes");
        }

        // When the tree is too thin to act from.
        check("an empty screen needs a picture", Observe.needsPicture(0, 0), "said no");
        check("a screen of unlabelled icons needs a picture", Observe.needsPicture(2, 30), "said no");
        check("a screen with words does not", !Observe.needsPicture(5, 30), "said yes");

        // The line the model reads instead of the same list again.
        String line = Observe.unchangedLine(12, 800);
        check("the unchanged line names the observation", line.contains("#12"), line);
        check("the unchanged line says the numbers still hold", line.contains("same numbers"), line);

        // A reading carries its own list, and counts what can be read off it.
        Observation o = new Observation(3, 5000, 0, 1080, 2400, "com.android.settings", 3,
                Arrays.asList("#1 [Button] \"Wi-Fi\" @10,20 click", "#2 [Button] @30,40 click",
                        "#3 [Switch] \"Bluetooth\" @50,60 click"),
                Observation.TREE, Observation.fingerprintOf(Arrays.asList("a", "b")), "body");
        check("the reading keeps its own list", o.list.size() == 3, "" + o.list.size());
        check("the reading counts the labelled elements", o.labelled() == 2, "" + o.labelled());
        check("the reading keeps its fingerprint", !o.fingerprint.isEmpty(), o.fingerprint);
        check("two readings of the same list share a fingerprint",
                Observation.fingerprintOf(Arrays.asList("a", "b")).equals(o.fingerprint), o.fingerprint);
        check("a different list has a different fingerprint",
                !Observation.fingerprintOf(Arrays.asList("a", "c")).equals(o.fingerprint), o.fingerprint);
        check("the line says where the reading came from", !o.line(5000).contains("picture"), o.line(5000));
        Observation pic = new Observation(4, 0, 0, 0, 0, "", 0, Arrays.asList(), Observation.PICTURE, "", "");
        check("a picture reading says so", pic.line(0).contains("picture"), pic.line(0));

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
