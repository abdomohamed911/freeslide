import com.freeslide.Checkpoint;
import com.freeslide.Interrupted;

/**
 * A run that died with the process left no trace on the phone: the chat showed the request and no
 * reply, and the chip was back to idle. These checks pin what the app says instead.
 */
public class InterruptedTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static Checkpoint.Saved saved(String last, String pending, String group, int step, long at) {
        return Checkpoint.decode(Checkpoint.encode("c1", "open Settings and turn on Wi-Fi", "read the screen",
                last, pending, group, step, at));
    }

    public static void main(String[] a) {
        long now = 1_800_000_000_000L;

        ok(Interrupted.worth(saved("opened com.android.settings", "", "", 3, now - 60_000), false, now),
                "a fresh note with nothing running is worth showing");
        ok(!Interrupted.worth(saved("opened com.android.settings", "", "", 3, now - 60_000), true, now),
                "a run that is going now is not interrupted");
        ok(!Interrupted.worth(saved("opened com.android.settings", "", "", 3, now - Checkpoint.MAX_AGE_MS - 1), false, now),
                "a note from yesterday is not picked up");
        ok(!Interrupted.worth(null, false, now), "no note, nothing to say");

        String line = Interrupted.line(saved("opened com.android.settings", "press Send", "ASK", 4, now - 60_000));
        ok(line.startsWith("Interrupted:"), "the line says interrupted first");
        ok(line.contains("step 4"), "the line says where it stopped");
        ok(line.contains("opened com.android.settings"), "the line says the last action that was confirmed");
        ok(line.contains("press Send") && line.contains("unknown"), "an action in flight is named as unknown");
        ok(line.contains("Resume") && line.contains("Stop"), "the line offers the one choice there is");

        String card = Interrupted.cardLine(saved("opened com.android.settings", "", "", 2, now), false);
        ok(card.contains("step 2"), "the card says where it stopped");
        ok(card.contains("Screen control is off"), "the card says screen control needs turning back on");
        String on = Interrupted.cardLine(saved("opened com.android.settings", "", "", 2, now), true);
        ok(!on.contains("Screen control is off"), "with the screen control on, the card does not nag");

        System.out.println("InterruptedTest ok: " + checks + " checks");
    }
}
