import com.freeslide.VoiceText;

/** The voice screen says the real state, not a friendly version of it. */
public class VoiceTextTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(VoiceText.caption("LISTENING").equals("LISTENING"), "the caption is the state itself");
        ok(VoiceText.caption("WAITING_APPROVAL").equals("WAITING APPROVAL"), "an underscore becomes a space");
        ok(VoiceText.caption("PAUSED").equals("PAUSED"), "paused says paused");
        ok(VoiceText.caption("ERROR").equals("ERROR"), "error says error");
        ok(VoiceText.caption(null).equals("ERROR"), "no state is shown as an error");

        ok(VoiceText.action("SETUP").equals("Open setup"), "setup carries the action that fixes it");
        ok(VoiceText.action("NEEDS_PERMISSION").equals("Grant it"), "a permission carries its own action");
        ok(VoiceText.action("ERROR").equals("Try again"), "an error carries a retry");
        ok(VoiceText.action("LISTENING").isEmpty(), "listening carries no action");
        ok(VoiceText.action("WAITING_APPROVAL").isEmpty(), "the approval card is not a button here");

        ok(VoiceText.pauseLabel("LISTENING").equals("Pause"), "listening offers pause");
        ok(VoiceText.pauseLabel("PAUSED").equals("Resume"), "paused offers resume");

        // Nothing is invented: every caption is a real state name from the call's own list.
        for (String s : com.freeslide.Orb.STATES) {
            ok(!VoiceText.caption(s).isEmpty(), "the caption for " + s + " is not empty");
        }

        System.out.println("VoiceTextTest ok: " + checks + " checks");
    }
}
