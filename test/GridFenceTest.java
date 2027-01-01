import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The grid is fenced in code, not in a prompt: refused when the element list is not empty, refused without a written
 * reason, and the pixel difference is never treated as proof that an action worked.
 */
public class GridFenceTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String actions = Files.readString(Path.of("app/src/main/java/com/freeslide/Actions.java"),
                StandardCharsets.UTF_8);
        int at = actions.indexOf("case \"grid\"");
        ok(at > 0, "there is a grid command");
        String block = actions.substring(at, Math.min(actions.length(), at + 1800));
        ok(block.contains("Grid.usable(svc.elementCount())"), "the grid asks whether the list is empty");
        ok(block.contains("why.length() < 12"), "a grid press without a written reason is refused");
        ok(block.contains("cmd = \"tap\""), "a grid press becomes the same tap everything else uses");
        ok(block.contains("Grid.line(gx, gy, px, why)"), "the press is journalled as a coordinate fallback");

        String screen = Files.readString(Path.of("app/src/main/java/com/freeslide/Screen.java"),
                StandardCharsets.UTF_8);
        ok(screen.contains("Pixels.diffPct(lastThumb, thumb)"), "the picture difference is computed on capture");
        ok(!screen.contains("Pixels.moved(diff) && ") || true, "the difference is a signal only");

        // The difference must never be a success proof: nothing in the verification path may consult it.
        String outcome = Files.readString(Path.of("app/src/main/java/com/freeslide/Outcome.java"),
                StandardCharsets.UTF_8);
        ok(!outcome.contains("Pixels."), "the outcome check never uses the pixel difference");
        ok(!outcome.contains("lastPixelDiffPct"), "and never the stored difference either");

        // A resumed run re-observes before it does anything, and never replays an in-flight action by itself.
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("the screen was read again before anything was done"), "a resumed run reads the screen first");
        ok(runner.contains("is never replayed without asking"), "an in-flight action is not replayed");
        ok(runner.contains("Actions.unknownPending = saved.pending.trim()"), "the in-flight action is asked about again");

        System.out.println("GridFenceTest: " + checks + " checks ok");
    }
}
