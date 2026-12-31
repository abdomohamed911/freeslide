import com.freeslide.Stored;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * What may be written to the chat file.
 *
 * The failure this guards: Google's search suggestions, or the grounding links that came with them,
 * end up saved on the device. The terms allow the answer text as chat history for two years and allow
 * the suggestions only for the minimum time needed to comply with the law, so the stored message must
 * be text and nothing else.
 */
public class StoredTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        // Text is kept.
        ok(Stored.onlyText("Barcelona beat Real Sociedad 3-0 on 19 December.").equals(
                "Barcelona beat Real Sociedad 3-0 on 19 December."), "plain answer text is stored as it is");
        ok(Stored.clean("Barcelona beat Real Sociedad 3-0 on 19 December."), "and it counts as clean");

        // A suggestion block is not text.
        String block = "<div class=\"gsc-results\"><a href=\"https://vertexaisearch.cloud.google.com/x\">Search</a></div>";
        String stripped = Stored.onlyText("Answer.\n" + block);
        ok(!stripped.contains("<"), "no tag survives the store");
        ok(!stripped.toLowerCase().contains("vertexaisearch"), "no grounding redirect survives the store");
        ok(stripped.startsWith("Answer."), "the answer itself is kept");

        // The checks the test asks for: no block, no grounding uri, no grounding link.
        ok(!Stored.clean(block), "a suggestion block is not clean");
        ok(!Stored.clean("see https://vertexaisearch.cloud.google.com/grounding-api-redirect/abc"), "a grounding uri is not clean");
        ok(!Stored.clean("https://www.google.com/search?q=barcelona"), "a google search link is not clean");
        ok(!Stored.clean("{\"searchEntryPoint\":{\"renderedContent\":\"x\"}}"), "a grounding metadata blob is not clean");
        ok(Stored.clean(""), "an empty message is clean");

        // The two years the terms give.
        long now = 1_800_000_000_000L;
        ok(!Stored.expired(now - 1000, now), "a message from a second ago is kept");
        ok(!Stored.expired(now - Stored.KEEP_MS + 1000, now), "one just inside two years is kept");
        ok(Stored.expired(now - Stored.KEEP_MS - 1000, now), "one just past two years is dropped");
        ok(!Stored.expired(0, now), "a message with no time is not treated as ancient");

        // And the code does what this says: Chats writes through onlyText and reads through it too.
        String chats = Files.readString(Path.of("app/src/main/java/com/freeslide/Chats.java"), StandardCharsets.UTF_8);
        ok(chats.contains("Stored.onlyText(text)"), "Chats stores only text");
        ok(chats.contains("Stored.onlyText(mo.optString"), "and cleans what it reads back");
        ok(chats.contains("Stored.expired(at, now)"), "and drops messages past the two year limit");
        ok(chats.contains("hadSuggestions"), "and rewrites a file that still holds suggestion blocks");
        ok(!chats.contains("\"search\""), "nothing named search is written any more");
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"), StandardCharsets.UTF_8);
        int store = main.indexOf("Chats.add(chatId, \"agent\", stored)");
        ok(store > 0, "the answer is stored as the body plus the timing line only");
        ok(!main.contains("Chats.add(chatId, \"agent\", full, "), "no call passes a suggestion block into storage");

        System.out.println("  ok    stored: text only, no block and no grounding link, two year trim, migration present");
        System.out.println("        " + checks + " checks");
    }
}
