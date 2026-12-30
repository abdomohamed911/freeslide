import com.freeslide.ChatFlow;

/** The dots say "no answer yet", and they stop the moment there is one. */
public class ChatFlowTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(ChatFlow.awaitingReply("RUNNING", "you"), "a running task after the owner spoke shows the dots");
        ok(ChatFlow.awaitingReply("WAITING", "you"), "waiting for approval shows them too");
        ok(!ChatFlow.awaitingReply("RUNNING", "agent"), "once the agent has said something, no dots");
        ok(!ChatFlow.awaitingReply("IDLE", "you"), "an idle chat shows no dots");
        ok(!ChatFlow.awaitingReply("DONE", "you"), "a finished task shows no dots");
        ok(!ChatFlow.awaitingReply("FAILED", "you"), "a failed one shows none either");
        ok(!ChatFlow.awaitingReply(null, null), "no state and no speaker shows nothing");
        ok(ChatFlow.awaitingReply("running", " YOU "), "the words are matched without regard to case or spaces");

        System.out.println("ChatFlowTest ok: " + checks + " checks");
    }
}
