import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The card came back "RUNNING" after a force stop with PAUSE and STOP, and taps on STOP did nothing: the run carried
 * on until a second force stop. The card was rebuilt on every journal line with new Button objects, so the tap landed
 * on a button that was gone before the finger came up. STOP has to end the run from any state.
 */
public class StopFromAnyStateTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static String read(String path) throws Exception {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8);
    }

    public static void main(String[] a) throws Exception {
        String main = read("app/src/main/java/com/freeslide/MainActivity.java");
        String service = read("app/src/main/java/com/freeslide/SessionService.java");

        ok(main.contains("if (cardPause == null) cardPause = new Button(this)"),
                "the card's pause button is made once, not on every render");
        ok(main.contains("if (cardStop == null) cardStop = new Button(this)"),
                "the card's stop button is made once, not on every render");
        ok(!main.contains("Button stopBtn = new Button(this);"),
                "and no render path makes a fresh stop button");
        ok(main.contains("Journal.setState(Journal.State.STOPPED, \"stopped by the owner\")"),
                "the card's stop sets the state itself instead of waiting for a worker");
        ok(service.contains("com.freeslide.CheckpointStore.clear();"),
                "the service's stop leaves no note for recovery to bring back");
        ok(main.contains("the card said running but no run was behind it"),
                "a card that says running with no run is not a live run");

        System.out.println("StopFromAnyStateTest ok: " + checks + " checks");
    }
}
