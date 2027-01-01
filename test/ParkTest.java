import com.freeslide.Park;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A dialog the phone is showing does not stop a run: the run waits for the owner's answer and carries on.
 *
 * This is the row that failed on 1.44.74. A capture-consent prompt was up from 14:45:05 to 14:45:20 and the journal
 * had nothing between the send and "14:45:22 checkpoint: picked up a run that stopped at step 0": the run had already
 * stopped when the dialog appeared, so there was no parked run for any poll to keep alive. The fix is not a faster
 * poll, it is that the wait keeps the run alive. These checks hold that shape, including in the loop's own source,
 * because the failure this project keeps repeating is a mechanism that hangs off a path the situation never reaches.
 */
public class ParkTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        ok(Park.LOOK_MS > 0 && Park.LOOK_MS <= 2000,
                "a parked run looks once a second, so a dialog that goes away is seen within a second");
        ok(Park.CEILING_MS >= 120000 && Park.CEILING_MS <= 900000,
                "the wait has a ceiling in minutes, not a count of looks");
        ok(Park.ceilingMinutes() == 5, "the ceiling is five minutes (" + Park.ceilingMinutes() + ")");

        ok(Park.stillWaiting(0), "a run that has just met a dialog waits");
        ok(Park.stillWaiting(Park.CEILING_MS - 1), "it keeps waiting a millisecond before the ceiling");
        ok(!Park.stillWaiting(Park.CEILING_MS), "it stops waiting at the ceiling");
        ok(!Park.stillWaiting(-1), "a negative wait is not waiting");

        ok(Park.began("sharing your screen").contains("waiting, not stopping"),
                "the journal says the run waits instead of stopping");
        ok(Park.answered("sharing your screen").contains("carries on from the same step"),
                "and says the run carries on from the same step");
        ok(Park.tooLong("sharing your screen").contains("5 minutes"),
                "the ceiling line gives the time that was spent");
        ok(!Park.tooLong("sharing your screen").toLowerCase().contains("press allow"),
                "and never says it will answer the dialog itself");
        ok(Park.began("").contains("a dialog") && Park.tooLong("").contains("a dialog"),
                "an unnamed dialog still reads as a sentence");

        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(!runner.contains("Permission.GIVE_UP_AFTER"),
                "nothing in the run stops after three looks at a dialog");
        ok(runner.contains("Park.stillWaiting("), "the run loop parks on the dialog instead");
        ok(runner.contains("Park.began(") && runner.contains("Park.answered("),
                "and both ends of the wait are written to the journal");
        ok(!runner.contains("\"I stopped: \" + Permission.gaveUp"),
                "no path sets FAILED the moment a dialog is seen");

        // The observation path names the dialog and leaves the step alone: the waiting happens in the loop, and the
        // branch that used to stop the run there must stay gone.
        int named = runner.indexOf("permissionUp = perm;");
        ok(named > 0, "the observation still names the dialog in front");
        String afterNamed = runner.substring(named, Math.min(runner.length(), named + 600));
        ok(!afterNamed.contains("stop();"),
                "and the observation no longer stops the run for seeing it");

        System.out.println("  ok    Park: waits once a second, ceiling " + Park.ceilingMinutes()
                + " minutes, the loop parks and never stops on the dialog");
        System.out.println("        " + checks + " checks");
    }
}
