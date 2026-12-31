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

    public static void main(String[] a) {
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

        System.out.println("TurnTest ok: " + checks + " checks");
    }
}
