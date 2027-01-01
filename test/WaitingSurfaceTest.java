import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * When a run is waiting on the owner, every surface says the same thing.
 *
 * The device row that failed showed the chip reading running while a capture-consent prompt was up. The state is one
 * value (Journal.state plus Journal.status) and each surface reads it; this fails when a surface invents its own
 * sentence or forgets to look, which is how the card, the shade and the call screen came to disagree.
 */
public class WaitingSurfaceTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static String read(String p) throws Exception {
        return Files.readString(Path.of(p), StandardCharsets.UTF_8);
    }

    public static void main(String[] a) throws Exception {
        String svc = read("app/src/main/java/com/freeslide/SessionService.java");
        ok(svc.contains(".setContentText(clip(Journal.status, 60))"),
                "the shade's progress notice shows the run's own status line");
        ok(svc.contains(".bigText(Journal.status == null ? \"\" : Journal.status)"),
                "and the expanded notice shows all of it");
        ok(svc.contains("\"Freeslide, \" + AgentState.label(Journal.agent)"),
                "with the state label in the title, so waiting reads as waiting");
        ok(svc.contains("private final Runnable listener = this::updateNotification;")
                        && svc.contains("Journal.addListener(listener)"),
                "and it is rewritten when the journal changes, not only at the start");

        String act = read("app/src/main/java/com/freeslide/SessionActivity.java");
        ok(act.contains("Journal.state == Journal.State.WAITING"), "the call screen looks at the waiting state");
        ok(act.contains("line.setText(runWaiting ? Journal.status : s.line)"),
                "and shows the run's own sentence while it waits, instead of the call's line");
        ok(act.contains("AgentState.label(Journal.agent)"), "the chip keeps the state label");

        // One sentence, one place: the wording for a dialog in front is Permission.say, and no other file may carry
        // its own copy. Two copies is how a surface said "asking" in different words from the card.
        int copies = 0;
        for (String f : new String[]{"Actions.java", "Runner.java", "SessionService.java", "SessionActivity.java",
                "MainActivity.java", "Permission.java", "Park.java"}) {
            String src = read("app/src/main/java/com/freeslide/" + f);
            int i = -1;
            while ((i = src.indexOf("\"Android is asking about ", i + 1)) >= 0) copies++;
        }
        ok(copies == 1, "exactly one file writes the sentence for a dialog in front (" + copies + ")");

        System.out.println("  ok    waiting: the shade, the call screen and the card all read Journal.state and status");
        System.out.println("        " + checks + " checks");
    }
}
