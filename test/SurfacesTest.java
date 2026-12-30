import com.freeslide.Surfaces;

/** Blur needs Android 12; below it the scrim is solid. */
public class SurfacesTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(!Surfaces.canBlur(30), "Android 11 has no window blur");
        ok(Surfaces.canBlur(31), "Android 12 does");
        ok(Surfaces.canBlur(35), "and so does 15");
        ok(Surfaces.scrimAlpha(30) == 0xFF, "below 31 the scrim is solid");
        ok(Surfaces.scrimAlpha(31) < 0xFF, "above it the scrim can be lighter because the blur does the rest");
        ok(Surfaces.scrimAlpha(31) > 0x80, "but it is still a scrim, not nothing");
        ok(Surfaces.scrimAlpha(35) == Surfaces.scrimAlpha(31), "every level from 31 up behaves the same");

        System.out.println("SurfacesTest ok: " + checks + " checks");
    }
}
