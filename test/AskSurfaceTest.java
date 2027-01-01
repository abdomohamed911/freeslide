import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The approval was seen only as a shade notification, and the card that asked the question was never seen
 * inside the app. Two things have to hold: the question gets a layer of its own so nothing about the bar can
 * hide it, and the app itself can answer it, so tapping the notification lands on the same words.
 */
public class AskSurfaceTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String overlay = Files.readString(Path.of("app/src/main/java/com/freeslide/Overlay.java"),
                StandardCharsets.UTF_8);
        ok(overlay.contains("private static void raise("), "the question has its own layer");
        ok(overlay.contains("askWindow"), "that layer is a window of its own");
        ok(overlay.contains("lp.gravity = Gravity.CENTER"), "it is centered, not left where the bar was left");
        ok(overlay.contains("TYPE_ACCESSIBILITY_OVERLAY"), "it draws over another app");
        ok(overlay.contains("public static String pendingAsk()"), "the app can ask what is waiting");
        ok(overlay.contains("public static boolean answerAsk(boolean yes)"), "the app can answer it");
        ok(overlay.contains("pending = reason;"), "the words the app shows are the words the ask was given");

        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(main.contains("Overlay.pendingAsk()"), "the app shows the waiting question");
        ok(main.contains("Overlay.answerAsk(true)"), "Allow once answers it");
        ok(main.contains("Overlay.answerAsk(false)"), "Deny answers it");
        ok(main.contains("addView(askCard, 0)"), "the card is at the top, where it is seen first");

        // A question that outlives its run blocks the next one, and nobody reports it: it looks like the app
        // being slow. Stopping a run clears the question, the layer and the wait.
        ok(overlay.contains("pending = null;"), "stopping clears the question");
        ok(overlay.contains("if (waiting != null) waiting.countDown();"), "stopping releases a blocked wait");
        ok(overlay.contains("MAIN.post(Overlay::dropAskWindow);"), "stopping takes the question's layer down");
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("Actions.refused = \"\";"), "a no does not outlive its run");
        ok(runner.contains("if (end != Journal.State.DONE)"), "a worked-around no never turns a done task into a stop");

        // A recovery that silently does nothing cannot be told from one that was never wired: every way of
        // finding nothing says so in the journal.
        // The task card holds Resume and Stop, and nothing called it, so the interrupted bubble promised two
        // buttons that were never drawn.
        ok(main.contains("renderTaskCard();"), "the task card is drawn");
        ok(main.split("renderTaskCard\\(\\);", -1).length >= 2, "and it is called, not only defined");
        ok(main.contains("notifications: the listener has seen"), "the journal says how many were seen");

        String mainRec = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        ok(mainRec.contains("recovery: there is no note on the disk"), "an empty disk is said out loud");
        ok(mainRec.contains("recovery: the note is from an earlier day"), "a stale note is said out loud");
        ok(mainRec.contains("recovery: a run is going now"), "a live run is said out loud");

        // The notification row was built once and never looked again, so a real grant still read "off".
        String setup = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupActivity.java"),
                StandardCharsets.UTF_8);
        ok(setup.contains("protected void onResume"), "Settings reads its own state when it is shown");
        ok(setup.indexOf("notifAccess();", setup.indexOf("protected void onResume")) > 0,
                "the notification row is read on resume, not only on create");

        // Allow once cleared the ask and nothing ran: the answer came back on a different screen and the
        // approval's own check turned that into "the approval expired", which the run read as a dead end.
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        ok(actions.contains("String askedPackage = svc.foreground();"), "the app the ask was about is recorded");
        ok(actions.contains("if (!returned && !nowPkg.equals(askedPackage) && !askedPackage.isEmpty())"),
                "a different screen is noticed when the answer has not already settled it");
        ok(actions.contains("so going back to "), "the app goes back to the app the question was about");
        ok(actions.contains("still the one asked about"), "and checks the control is the same one");
        ok(actions.contains("returned = true"), "one tap, one action: no second ask");
        // The expiry check still refused the first command after the answer, and only the re-issue got through.
        ok(actions.contains("so the answer stands"), "an answer with the same app and control is never expired");
        ok(actions.contains("boolean sameApp = nowPkg.equals(askedPackage)"), "the app the question named is compared");
        ok(actions.contains("so nothing was pressed"), "and it is not treated as a refusal");
        ok(actions.contains("ask: raised for "), "the raise is journaled");
        ok(actions.contains("ask: the answer came back "), "the answer is journaled");
        ok(overlay.contains("ask: answered "), "the surface that answered is journaled");
        ok(actions.contains("no change: the owner said yes while the app was showing Freeslide"),
                "when it cannot go back, the run is told plainly");

        String session = Files.readString(Path.of("app/src/main/java/com/freeslide/SessionService.java"),
                StandardCharsets.UTF_8);
        ok(session.contains("setContentIntent(open)"), "the notification opens the app");

        // Finding 7: reading what just arrived is asked in the flow, once, not left as a Settings row.
        String wizard = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupWizardActivity.java"),
                StandardCharsets.UTF_8);
        ok(wizard.contains("PAGE_LISTENER"), "the wizard has a page for notification access");
        ok(wizard.contains("ACTION_NOTIFICATION_LISTENER_SETTINGS"), "that page opens the access list");
        ok(wizard.contains("NotifSvc.ready()"), "it says whether it is on");
        ok(wizard.contains("PAGE_LAST"), "the last page is the last page, not the notifications page");

        System.out.println("AskSurfaceTest ok: " + checks + " checks");
    }
}
