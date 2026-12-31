import com.freeslide.Prompt;

/**
 * Android's background question dropped over the screen mid-task and the run waited on it. These checks
 * pin the recognition, so the bar can say it is the owner's question rather than a stall.
 */
public class PromptTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        ok(Prompt.background("Let app always run in background?\nAllow\nDon't allow"),
                "the background question is recognised");
        ok(Prompt.background("ALLOW FREESLIDE TO RUN IN THE BACKGROUND\nALLOW"), "it is recognised in caps");
        ok(!Prompt.background("Settings\nWi-Fi\nBluetooth"), "an ordinary screen is not it");
        ok(!Prompt.background("Notifications\nAllow notifications"), "a permission screen without the words is not it");
        ok(!Prompt.background(""), "an empty screen is not it");
        ok(!Prompt.background(null), "no screen is not it");
        ok(!Prompt.background("Run in background"), "the words alone, with no answer to give, are not it");


        // A run killed in its first second left nothing: the note was written per action.
        String runner;
        try {
            runner = java.nio.file.Files.readString(
                    java.nio.file.Path.of("app/src/main/java/com/freeslide/Runner.java"),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Runner.java could not be read: " + e);
        }
        ok(runner.contains("Actions.saveCheckpoint(\"\", \"\");"), "the note goes down when the run starts");
        int start = runner.indexOf("Actions.goal = goal;");
        int note = runner.indexOf("Actions.saveCheckpoint(\"\", \"\");");
        ok(start > 0 && note > start, "before the first action, right after the goal is known");
        ok(runner.contains("Prompt.background("), "the run itself notices Android's question, not only an action");

        System.out.println("PromptTest ok: " + checks + " checks");
    }
}
