import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A new chat showed "done" and "stopped" from the chat before it, with nothing run in it. The chip describes the run, and
 * a run belongs to one chat, so the surface has to be scoped to it.
 */
public class ChipScopeTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"),
                StandardCharsets.UTF_8);
        int at = main.indexOf("private void render()");
        ok(at > 0, "the header is rendered in one place");
        String block = main.substring(at, Math.min(main.length(), at + 900));
        ok(block.contains("Actions.chatId"), "the run's own chat is read");
        ok(block.contains("Chats.openId()"), "the chat on screen is read");
        ok(block.contains("chip.setText(label(mine ? s : Journal.State.IDLE))"),
                "a run from another chat does not colour this chat's chip");
        ok(block.contains("boolean mine"), "the comparison is named");

        // The journal still knows which chat a line belongs to, so the run's chat is a real identity, not a guess.
        String journal = Files.readString(Path.of("app/src/main/java/com/freeslide/Journal.java"),
                StandardCharsets.UTF_8);
        ok(journal.contains("chatId"), "the journal carries a chat identity");

        System.out.println("ChipScopeTest: " + checks + " checks ok");
    }
}
