import com.freeslide.Orb;

/** Every state of a call has one look, and no state can borrow another's. */
public class OrbTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        // Every state the call can be in is mapped, and mapped to the shape the reference showed.
        Orb.Look setup = Orb.look("SETUP");
        ok(setup.shape == Orb.Shape.DIM && setup.hasAction, "SETUP is a dim circle with an action");

        Orb.Look perm = Orb.look("NEEDS_PERMISSION");
        ok(perm.shape == Orb.Shape.DIM && perm.hasAction, "NEEDS_PERMISSION is a dim circle with an action");

        Orb.Look connecting = Orb.look("CONNECTING");
        ok(connecting.shape == Orb.Shape.SPIN, "CONNECTING is a spinning ring");
        ok(connecting.spinPeriodMs == 1200, "the ring turns once every 1200 ms");

        Orb.Look ready = Orb.look("READY");
        ok(ready.shape == Orb.Shape.FILL, "READY fills the ring into a solid circle");
        ok(ready.spinPeriodMs > 0, "the fill still has a period to run at");

        Orb.Look listening = Orb.look("LISTENING");
        ok(listening.shape == Orb.Shape.PULSE, "LISTENING pulses");
        ok(listening.followsMicrophone, "the pulse follows the microphone");
        ok(!listening.followsOutput, "and not the output");
        ok(listening.pulseAmplitude > 0f, "the pulse has an amplitude");

        Orb.Look working = Orb.look("WORKING");
        ok(working.shape == Orb.Shape.BLOB, "WORKING is the morphing blob");
        ok(!working.followsMicrophone && !working.followsOutput, "the blob follows no level");

        Orb.Look approval = Orb.look("WAITING_APPROVAL");
        ok(approval.shape == Orb.Shape.STILL_WARN, "WAITING_APPROVAL is a still warning circle");
        ok(approval.showsApproval, "and carries the approval card");
        ok(!approval.interruptible, "a still circle is not interruptible");

        Orb.Look paused = Orb.look("PAUSED");
        ok(paused.shape == Orb.Shape.STILL_DIM, "PAUSED is a grey still circle");

        Orb.Look ended = Orb.look("ENDED");
        ok(ended.shape == Orb.Shape.GONE && !ended.showsCaption, "ENDED is on its way out");

        Orb.Look error = Orb.look("ERROR");
        ok(error.shape == Orb.Shape.OUTLINE_DANGER, "ERROR is a danger outline");
        ok(error.hasAction, "ERROR carries a retry");
        ok(Orb.look(null) == error, "an unknown state looks like an error, not like progress");

        // Speaking needs a real output signal; without one it stays listening.
        Orb.Look speaking = Orb.speaking(true);
        ok(speaking.shape == Orb.Shape.PILLS, "speaking with a signal is the four pills");
        ok(speaking.followsOutput && speaking.interruptible, "and it can be interrupted");
        ok(Orb.speaking(false).shape == Orb.Shape.PULSE, "no output signal means it is still listening");

        // Levels.
        ok(Orb.level(-1f) == 0f, "a negative level is silence");
        ok(Orb.level(2f) == 1f, "a level over one is full");
        ok(Math.abs(Orb.pulseScale(0f) - 0.96f) < 1e-6, "silence draws the pulse at 0.96");
        ok(Math.abs(Orb.pulseScale(1f) - 1.04f) < 1e-6, "full level draws the pulse at 1.04");
        ok(Math.abs(Orb.pulseScale(0.5f) - 1.0f) < 1e-6, "half level draws it at 1.0");
        ok(Orb.barHeight(0f, 0) >= 0.15f, "a bar at silence is not flat");
        ok(Orb.barHeight(1f, 3) <= 1f, "a bar never goes past its height");

        // The looks are distinct: two states that look the same would be a bug the eye could not see.
        ok(connecting.shape != listening.shape, "connecting and listening do not look the same");
        ok(approval.colour.equals(Orb.WARN), "the approval circle uses the warning token");
        ok(error.colour.equals(Orb.DANGER), "the error outline uses the danger token");

        System.out.println("OrbTest ok: " + checks + " checks");
    }
}
