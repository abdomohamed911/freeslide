import com.freeslide.Turn;

/**
 * The live call answered room speech as if it were a question, in a language nobody had chosen. These checks
 * pin the rule that was given to the model and the line the transcript gets when a voice was not for it.
 */
public class TurnTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        ok(Turn.RULE.contains("meant for you"), "the rule says what to answer");
        ok(Turn.RULE.contains("say nothing at all"), "and that room speech gets nothing");
        ok(Turn.RULE.contains("finish the answer"), "its own reply is not cut by the room");
        ok(Turn.RULE.contains("Never change the language"), "the language stays pinned");
        ok(Turn.RULE.contains("owner stopping you"), "only the owner stops it");

        ok(Turn.looksAddressed("Can you set a timer for ten minutes?"), "a question to the app is addressed");
        ok(Turn.looksAddressed("what is the weather"), "so is a plain question");
        ok(Turn.looksAddressed("Freeslide, open the clock"), "by name");
        ok(!Turn.looksAddressed("pass the salt"), "a sentence to the room is not");
        ok(!Turn.looksAddressed("we should leave at six"), "nor a remark to someone else");
        ok(!Turn.looksAddressed(""), "and silence is not");
        ok(!Turn.looksAddressed(null), "nor nothing at all");

        String line = Turn.notForMe("pass the salt please");
        ok(line.startsWith("heard: "), "the transcript says what was heard");
        ok(line.endsWith("- not for me"), "and that it was not for the app");
        ok(Turn.notForMe("a".repeat(200)).length() <= 140, "a long line is shortened");

        // Silence on its own cannot be told from stuck, so the transcript says which it was.
        ok(Turn.noAnswer("what time is it").startsWith("heard: "), "an unanswered question is recorded");
        ok(Turn.noAnswer("what time is it").endsWith("- no answer came back"), "and named as unanswered");
        ok(!Turn.noAnswer("x").endsWith("- not for me"), "an addressed question is never called not-for-me");
        ok(Turn.notForMe("pass the salt").endsWith("- not for me"), "a room sentence is named as not for me");

        String live = java.nio.file.Files.readString(
                java.nio.file.Path.of("app/src/main/java/com/freeslide/Live.java"), java.nio.charset.StandardCharsets.UTF_8);
        ok(live.contains("Turn.looksAddressed(you) ? Turn.noAnswer(you) : Turn.notForMe(you)"),
                "the call writes which kind of silence it was");
        ok(live.contains("not for me, so nothing was answered"), "and journals the same distinction");

        System.out.println("TurnTest ok: " + checks + " checks");
    }
}
