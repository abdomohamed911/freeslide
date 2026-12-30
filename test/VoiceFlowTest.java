import com.freeslide.VoiceFlow;

/** The meter rises at once and falls gently, and an interrupt lands in listening. */
public class VoiceFlowTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        // A raw RMS of speech moves the orb; silence lets it down gently rather than snapping.
        float l1 = VoiceFlow.fromRms(0.05, 0f);
        ok(l1 > 0.2f, "speech moves the level well off zero (" + l1 + ")");
        float l2 = VoiceFlow.fromRms(0.05, l1);
        ok(Math.abs(l2 - l1) < 1e-6, "the same sound keeps the same level");
        float falling = VoiceFlow.fromRms(0f, 0.8f);
        ok(falling > 0.7f && falling < 0.8f, "silence lets the level fall gently (" + falling + ")");
        float falling2 = VoiceFlow.fromRms(0f, falling);
        ok(falling2 < falling, "and keeps falling");
        ok(VoiceFlow.fromRms(1.0, 0f) == 1f, "a very loud buffer is clamped to full");
        ok(VoiceFlow.fromRms(-0.5, 0f) >= 0f, "a negative RMS is treated as sound, not as nothing below zero");
        ok(VoiceFlow.fromRms(0.01, 0f) < VoiceFlow.fromRms(0.1, 0f), "a louder buffer reads higher");

        // An interrupt lands in listening, from the states where an interrupt means something.
        ok(VoiceFlow.afterInterrupt("LISTENING").equals("LISTENING"), "listening stays listening");
        ok(VoiceFlow.afterInterrupt("WORKING").equals("LISTENING"), "an interrupt while working returns to listening");
        ok(VoiceFlow.afterInterrupt("READY").equals("LISTENING"), "and from ready");
        ok(VoiceFlow.afterInterrupt("PAUSED").equals("PAUSED"), "a paused call is not interrupted into listening");
        ok(VoiceFlow.afterInterrupt("ENDED").equals("ENDED"), "an ended call stays ended");
        ok(VoiceFlow.afterInterrupt("ERROR").equals("ERROR"), "an error stays an error");
        ok(VoiceFlow.afterInterrupt(null).equals("ERROR"), "no state is an error");

        ok(VoiceFlow.interruptible("LISTENING"), "listening can be interrupted");
        ok(VoiceFlow.interruptible("WORKING"), "working can be interrupted");
        ok(!VoiceFlow.interruptible("PAUSED"), "a paused call cannot be interrupted");
        ok(!VoiceFlow.interruptible("WAITING_APPROVAL"), "an approval is not interrupted by a tap on the orb");
        ok(!VoiceFlow.interruptible("ENDED"), "an ended call cannot be interrupted");

        System.out.println("VoiceFlowTest ok: " + checks + " checks");
    }
}
