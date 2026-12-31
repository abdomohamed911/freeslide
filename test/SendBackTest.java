import com.freeslide.Front;

/**
 * Two of the first four steps of a run were "open com.google.android.deskclock" while Clock was already in front,
 * because the app's own screen kept coming forward between steps and the model was observing itself. The run has to
 * notice that and go back to where it was working, a limited number of times.
 */
public class SendBackTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        String own = "com.freeslide";
        ok(Front.sendBack(own, own, "com.google.android.deskclock", 0), "our own screen sends the run back");
        ok(!Front.sendBack("com.google.android.deskclock", own, "com.google.android.deskclock", 0),
                "the app it is working in does not");
        ok(!Front.sendBack(own, own, "", 0), "with nowhere to go back to it does nothing");
        ok(!Front.sendBack(own, own, "com.google.android.deskclock", 3), "and it stops after three tries");
        ok(Front.sendBack(own, own, "com.google.android.deskclock", 2), "the third try still goes back");

        System.out.println("SendBackTest ok: " + checks + " checks");
    }
}
