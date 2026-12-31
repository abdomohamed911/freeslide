import com.freeslide.Ask;

/**
 * The approval the owner never saw in the app, and the one he did see in the shade, in machine words:
 *   deleting something (this deletes something: "#4 [Button] "Delete" id=delete_button @1...)
 * These checks pin the sentence and the absence of ids, indexes and points in it.
 */
public class AskTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        String device = "this deletes something: #4 [Button] \"Delete\" id=delete_button @100,240";
        String q = Ask.question(device);
        ok(q.startsWith("Delete this?"), "the delete ask starts with the verb in plain words: " + q);
        ok(q.contains("\"Delete\""), "the control's own words are quoted: " + q);
        ok(!q.contains("#4"), "no list index in the question");
        ok(!q.contains("id="), "no element id in the question");
        ok(!q.contains("@"), "no coordinate in the question");
        ok(!q.contains("Button"), "no widget class in the question");

        ok(Ask.question("this sends something to someone else: \"Send\"").startsWith("Send this?"),
                "a send is a send");
        ok(Ask.question("this spends money: \"Buy\"").startsWith("Pay this?"), "money is pay");
        ok(Ask.question("this makes a call: \"Call\"").startsWith("Call this?"), "a call is a call");
        ok(Ask.question("something").equals("Do this?"), "with no control words it still asks a question");
        ok(Ask.question("").equals("Do this?"), "an empty reason still asks a question");

        ok(Ask.label("this deletes something: #4 [Button] \"Delete\" id=x").equals("Delete"),
                "the label is the quoted words only");
        ok(Ask.label("no quotes here").isEmpty(), "no words, no label");
        String longLabel = Ask.label("x \"" + "a".repeat(90) + "\"");
        ok(longLabel.endsWith("\u2026") && longLabel.length() <= 61, "a long label is shortened");

        String rec = Ask.journal(q, device);
        ok(rec.startsWith("ask: ") && rec.contains("id=delete_button"), "the journal keeps the raw reason");

        // A no used to end the run as a bare "failed" chip, which reads as a crash.
        String refused = com.freeslide.Ask.refused(q);
        ok(refused.startsWith("Stopped: you said no"), "a no reads as a stop, not a failure: " + refused);
        ok(refused.contains("nothing was deleted"), "a no says what did not happen");
        ok(com.freeslide.Ask.refused("Send this?").contains("nothing was sent"), "the send shape");
        ok(com.freeslide.Ask.refused("Pay this?").contains("nothing was paid"), "the pay shape");
        ok(com.freeslide.Ask.refused("Call this?").contains("no call was made"), "the call shape");
        ok(com.freeslide.Ask.refused("Do this?").contains("nothing was done"), "the fallback shape");
        ok(!refused.contains("failed"), "the word failed never appears in it");
        ok(refused.contains("The control says \"Delete\""), "the no says what the control said: " + refused);
        ok(com.freeslide.Ask.refused("Do this?").equals("Stopped: you said no, so nothing was done."),
                "with no control words it stays short");

        System.out.println("AskTest ok: " + checks + " checks");
    }
}
