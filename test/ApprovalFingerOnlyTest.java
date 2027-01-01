import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * An approval the agent can press is not an approval. The card stays finger-only: it is drawn in an overlay window the
 * app's own service does not read, its buttons carry no id or description anything could address, and every automated
 * path is refused while it is up. Remote stop is still allowed, because stopping is not approving.
 */
public class ApprovalFingerOnlyTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String overlay = Files.readString(Path.of("app/src/main/java/com/freeslide/Overlay.java"),
                StandardCharsets.UTF_8);
        ok(overlay.contains("TYPE_ACCESSIBILITY_OVERLAY"), "the card is an accessibility overlay window");
        ok(!overlay.contains("allow.setContentDescription"), "the allow button has no description to address it by");
        ok(!overlay.contains("deny.setContentDescription"), "the deny button has no description either");
        ok(!overlay.contains("allow.setId("), "the allow button has no id");
        ok(!overlay.contains("deny.setId("), "the deny button has no id");

        // The agent cannot press its own screen, and that includes the card drawn over another app.
        String gate = Files.readString(Path.of("app/src/main/java/com/freeslide/Gate.java"),
                StandardCharsets.UTF_8);
        ok(gate.contains("Windows.Kind.OWN"), "the gate knows our own screen");
        ok(gate.contains("isEscape"), "only the escape commands pass from it");

        // The control API goes through the same gate, so a remote tap cannot answer the card either.
        String api = Files.readString(Path.of("app/src/main/java/com/freeslide/HttpApi.java"),
                StandardCharsets.UTF_8);
        ok(api.contains("Safety.of(act"), "the API asks Safety before it acts");

        // Stopping is never blocked by an open card.
        String service = Files.readString(Path.of("app/src/main/java/com/freeslide/SessionService.java"),
                StandardCharsets.UTF_8);
        ok(service.contains("stopFromOverlay"), "the stop path exists and hides the card");
        ok(overlay.contains("stoppedWhileAsking = true"), "a stop while the card is up is recorded as a stop");

        System.out.println("ApprovalFingerOnlyTest: " + checks + " checks ok");
    }
}
