import com.freeslide.Observation;
import com.freeslide.Vision;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A picture may propose, but the proposal has to land on one real element in the reading it came from,
 * and bare coordinates need a reason. These are the cases that decide whether a guess can become a touch.
 */
public class VisionTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static Observation.Element el(int id, String text, int l, int t, int r, int b) {
        return new Observation.Element(id, text, "", "android.widget.Button", true, false, false, false,
                l, t, r, b, Arrays.asList("click"));
    }

    static Observation obs() {
        List<Observation.Element> els = new ArrayList<>();
        els.add(el(1, "Search", 0, 0, 300, 100));
        els.add(el(2, "Search settings", 0, 110, 300, 210));
        els.add(el(3, "Sign in", 0, 220, 300, 320));
        return new Observation(7L, 1000L, 0, 1080, 2400, "com.android.chrome", els.size(),
                new ArrayList<>(), Observation.TREE, "fp", "", els);
    }

    public static void main(String[] a) {
        Observation o = obs();

        ok(Vision.byName("Sign in", o) == 3, "an exact name lands on its element");
        ok(Vision.byName("sign in", o) == 3, "the name is matched without regard to case");
        ok(Vision.byName("settings", o) == 2, "a unique part of a name lands on that one element");
        ok(Vision.byName("search", o) == 1, "an exact name wins over a longer one that contains it");
        ok(Vision.byName("nothing like it", o) == 0, "a name that is nothing here picks nothing");
        ok(Vision.byName("", o) == 0, "an empty proposal picks nothing");
        ok(Vision.byName("Sign in", null) == 0, "no reading means no match");

        // Two elements contain the same word, so the proposal is ambiguous and picks nothing.
        Observation two = new Observation(8L, 1000L, 0, 1080, 2400, "p", 2, new ArrayList<>(),
                Observation.TREE, "fp", "", Arrays.asList(el(1, "Add to cart", 0, 0, 100, 50),
                el(2, "Remove from cart", 0, 60, 100, 110)));
        ok(Vision.byName("cart", two) == 0, "two matches is an ambiguity, and it picks nothing");

        // A region from a picture lands on the element it mostly covers.
        ok(Vision.byBounds(10, 225, 290, 315, o) == 3, "a region inside one element lands on it");
        ok(Vision.byBounds(0, 0, 50, 50, o) == 1, "a region over the first element lands on it");
        ok(Vision.byBounds(600, 900, 800, 1100, o) == 0, "a region over no element lands on nothing");
        ok(Vision.byBounds(10, 10, 10, 60, o) == 0, "a region with no width lands on nothing");
        ok(Vision.byBounds(0, 0, 300, 100, o) == 1, "a region covering one element exactly lands on it");

        // Coordinates are the last resort, and the reason has to be a reason.
        ok(!Vision.coordinatesJustified(""), "no reason is refused");
        ok(!Vision.coordinatesJustified("   "), "a blank reason is refused");
        ok(!Vision.coordinatesJustified("x"), "a one-word reason is refused");
        ok(Vision.coordinatesJustified("the slider has no element in the tree"), "a stated reason is accepted");

        ok(Vision.notConfirmed("Sign in").contains("Sign in"), "the refusal names what was proposed");

        System.out.println("VisionTest ok: " + checks + " checks");
    }
}
