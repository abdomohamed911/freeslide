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

    public static void main(String[] a) throws Exception {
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
        ok(line.contains("Settings"), "a package name is said as an app, not as an id: " + line);
        ok(!line.contains("com.android"), "no package name reaches the bubble");
        ok(line.contains("press Send") && line.contains("unknown"), "an action in flight is named as unknown");
        ok(line.contains("Resume") && line.contains("Stop"), "the line offers the one choice there is");

        // The bubble a person reads must not carry the app's own record: step ids, task ids, cut-off goals.
        String raw = "s26-59 task=46a1c0c2-e730-489d-aa66-06154c6b8434|Open the Clock app and set an alarm for 6:10 AM";
        String plain = Interrupted.plain(raw);
        ok(!plain.contains("task="), "no task id in the bubble: " + plain);
        ok(!plain.contains("s26-59"), "no step id in the bubble");
        ok(plain.startsWith("Open the Clock app"), "the words it was doing are kept");
        ok(Interrupted.plain("press 4").equals("press 4"), "a plain action is left alone");
        ok(!Interrupted.line(saved(raw, "", "", 27, now - 1000)).contains("task="), "the line itself is plain");

        String card = Interrupted.cardLine(saved("opened com.android.settings", "", "", 2, now), false);
        ok(card.contains("step 2"), "the card says where it stopped");
        ok(card.contains("Screen control is off"), "the card says screen control needs turning back on");
        String on = Interrupted.cardLine(saved("opened com.android.settings", "", "", 2, now), true);
        ok(!on.contains("Screen control is off"), "with the screen control on, the card does not nag");

        // A run killed in its first second left nothing: the note must exist before the worker starts.
        String service = java.nio.file.Files.readString(
                java.nio.file.Path.of("app/src/main/java/com/freeslide/SessionService.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        int note = service.indexOf("the note went down when the run was asked for");
        int worker = service.indexOf("worker = new Thread(new Runner");
        ok(note > 0 && worker > note, "the note is written before the worker starts");
        ok(service.contains("CheckpointStore.write("), "and it is written there, not only in the run");
        String runner = java.nio.file.Files.readString(
                java.nio.file.Path.of("app/src/main/java/com/freeslide/Runner.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        ok(runner.contains("the note was cleared because the run ended"), "clearing the note says why in the journal");


        // A note with no steps is a run that never got going, and the card says that rather than guessing.
        String empty = Interrupted.cardLine(saved("", "", "", 0, now), true);
        ok(empty.startsWith("The last run stopped before its first step"), "an empty note says what it is: " + empty);
        ok(!empty.contains("while the app was closed"), "and does not pretend the app was closed mid-task");

        // A run that ends in its first seconds without the owner stopping it keeps its note.
        String runnerEnd = java.nio.file.Files.readString(
                java.nio.file.Path.of("app/src/main/java/com/freeslide/Runner.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        ok(runnerEnd.contains("the note was kept, because the run ended after"), "an early end keeps the note");
        ok(runnerEnd.contains("boolean ownerStop = end == Journal.State.STOPPED && saidNo"),
                "the owner's own stop is the exception");


        // The bubble carried the machine's words after the sentence.
        String withVerdict = Interrupted.plain("Open the Clock app and start a 7 minute timer. COMPLETED UNCERTAIN "
                + "[verification] verified by observation #7: UNCERTAIN: the screen did not change");
        ok(withVerdict.equals("Open the Clock app and start a 7 minute timer."), "no verdict words in the bubble: " + withVerdict);
        ok(!withVerdict.contains("observation"), "no observation number either");


        // The bubble had a doubled period, because the goal ends with one.
        Checkpoint.Saved dot = saved("Open the Clock app and start a 7 minute timer.", "", "", 3, now - 1000);
        ok(!Interrupted.line(dot).contains(".."), "no doubled period in the bubble: " + Interrupted.line(dot));

        System.out.println("InterruptedTest ok: " + checks + " checks");
    }
}
