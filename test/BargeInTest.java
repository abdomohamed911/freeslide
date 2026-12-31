import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The user's complaint: "the model does not talk to me well or cut-off". The reply was dying at the first
 * sound in the room, because the microphone kept streaming while it spoke and the server took that as an
 * interruption. Input is held while a reply plays, and handed over when it finishes.
 */
public class BargeInTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String src = Files.readString(Path.of("app/src/main/java/com/freeslide/Live.java"),
                StandardCharsets.UTF_8);
        ok(src.contains("private static final java.util.ArrayDeque<byte[]> held"), "input heard while it talks is held");
        ok(src.contains("if (speaking || speakingNow()) {"), "the mic checks whether it is talking");
        ok(src.contains("held.addLast(chunk);"), "and holds the frame instead of sending it");
        ok(src.contains("private static void flushHeld()"), "held input is handed over afterwards");
        ok(src.contains("flushHeld();"), "the moment the reply finishes");
        ok(src.contains("handing over "), "and the journal says how much was handed over");
        ok(src.contains("held.clear();"), "a stop throws the held input away");
        ok(src.contains("HELD_MAX"), "the hold has a ceiling, so it cannot grow without bound");
        ok(src.contains("Heard.without"), "the text-level echo drop is still there");
        // The owner still stops it: STOP, END CALL and the word stop.
        ok(src.contains("if (Heard.stop(you))"), "saying stop still ends the call");
        ok(src.contains("public static void interrupt()"), "and a tap still interrupts");

        System.out.println("BargeInTest ok: " + checks + " checks");
    }
}
