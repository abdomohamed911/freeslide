/**
 * The fingerprint cannot see a spinner or a video. A cheap thumbnail difference is the signal for "the screen is moving".
 */
public class PixelsTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static byte[] flat(int v) {
        byte[] b = new byte[com.freeslide.Pixels.SAMPLES];
        java.util.Arrays.fill(b, (byte) v);
        return b;
    }

    public static void main(String[] a) {
        ok(com.freeslide.Pixels.diffPct(flat(0), flat(0)) == 0, "an unchanged screen is zero");
        ok(com.freeslide.Pixels.diffPct(flat(0), flat(255)) == 100, "a full change is a hundred");
        ok(!com.freeslide.Pixels.moved(com.freeslide.Pixels.diffPct(flat(100), flat(101))),
                "one step of grey is not movement");
        ok(com.freeslide.Pixels.moved(com.freeslide.Pixels.diffPct(flat(0), flat(60))),
                "a visible change is movement");
        ok(com.freeslide.Pixels.diffPct(new byte[3], flat(0)) == -1, "arrays of the wrong size are not compared");
        ok(com.freeslide.Pixels.diffPct(null, flat(0)) == -1, "nothing is not compared");
        ok(com.freeslide.Pixels.diffPct(flat(255), flat(0)) == 100, "the difference is absolute, not signed");

        byte[] a1 = new byte[com.freeslide.Pixels.SAMPLES];
        byte[] b1 = new byte[com.freeslide.Pixels.SAMPLES];
        for (int i = 0; i < com.freeslide.Pixels.SAMPLES; i++) {
            a1[i] = (byte) (i * 3);
            b1[i] = (byte) (i * 3 + 20);
        }
        ok(com.freeslide.Pixels.diffPct(a1, b1) > 0, "a real pair of frames gives a real number");

        System.out.println("PixelsTest: " + checks + " checks ok");
    }
}
