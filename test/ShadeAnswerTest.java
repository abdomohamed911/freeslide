import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The card can be answered from the shade, and a run stops when screen control goes off under it.
 *
 * The 1.45.8 round: the card appeared and three injected taps on its Allow once changed nothing. Whether a finger would
 * reach it is unproven, so the shade carries the same two answers, wired to the same wait. The same round lost ten
 * minutes pressing a screen after Android turned the accessibility service off.
 */
public class ShadeAnswerTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String svc = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/SessionService.java")),
                StandardCharsets.UTF_8);
        ok(svc.contains("public static final String ACTION_ALLOW"), "the notice has an allow action of its own");
        ok(svc.contains("public static final String ACTION_DENY"), "and a deny");
        ok(svc.contains("Overlay.asking()"), "they are only offered while a card is waiting");
        ok(svc.contains("Overlay.answerAsk(yes)"), "and they answer the same wait the card does");
        ok(svc.contains("public static void refreshNotice()"), "the notice can be rebuilt the moment the card goes up");

        String overlay = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Overlay.java")),
                StandardCharsets.UTF_8);
        ok(overlay.contains("SessionService.refreshNotice()"), "and the card asks for it");
        ok(overlay.contains("public static boolean asking()"), "the card can say whether it is waiting");

        String runner = new String(Files.readAllBytes(Path.of("app/src/main/java/com/freeslide/Runner.java")),
                StandardCharsets.UTF_8);
        ok(runner.contains("Actions.closing = Setup.recovery(ctx())"),
                "a run that loses screen control says so, in the one sentence the app already has");
        ok(runner.contains("screen control went off at step"), "and the journal records the step it happened at");

        System.out.println("ShadeAnswerTest ok: " + checks + " checks");
    }
}
