import com.freeslide.Grounded;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The grounded request and the reading of its answer.
 *
 * The failure this guards: a question the model should have searched for comes back thin, dated or
 * invented because the body the app built was malformed, the answer was read out of the wrong part of
 * the response, or a 429 was treated as an answer instead of a fallback.
 */
public class GroundedTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        // quote(): every character that can break a JSON string.
        ok(Grounded.quote("plain").equals("\"plain\""), "a plain string is quoted");
        ok(Grounded.quote("a\"b").equals("\"a\\\"b\""), "a quote is escaped");
        ok(Grounded.quote("a\\b").equals("\"a\\\\b\""), "a backslash is escaped");
        ok(Grounded.quote("a\nb").equals("\"a\\nb\""), "a newline is escaped");
        ok(Grounded.quote("\t").equals("\"\\t\""), "a tab is escaped");
        ok(Grounded.quote("\u0001").equals("\"\\u0001\""), "a control character is escaped as \\u");
        ok(Grounded.quote("ماتش برشلونة").contains("ماتش"), "Arabic passes through unescaped");
        ok(Grounded.quote(null).equals("\"\""), "null is an empty string, never the word null");

        // body(): the shape Google expects, and the question in it.
        String body = Grounded.body("ماتش برشلونة الاخير ايه؟", "owner: hi\nyou: hello", "2026-12-31");
        ok(body.contains("\"system_instruction\""), "the body carries a system instruction");
        ok(body.contains("\"contents\":[{\"role\":\"user\""), "the body has one user turn");
        ok(body.contains("\"tools\":[{\"google_search\":{}}]"), "Google Search is switched on");
        ok(body.contains("2026-12-31"), "today's date is in the instruction");
        ok(body.contains("Earlier in this chat:"), "the history is carried with the question");
        ok(body.contains("ماتش برشلونة"), "the question itself is in the body");
        ok(body.contains("Question: "), "the question is labelled");
        ok(!body.contains("\"history\""), "the history is text in the turn, not a field Google would reject");
        // a quote in the question must not end the JSON early
        String tricky = Grounded.body("say \"hi\" now", "", "2026-12-31");
        ok(tricky.contains("say \\\"hi\\\" now"), "a quote in the question is escaped inside the body");
        ok(Grounded.body("q", null, "2026-12-31").contains("Question: q"), "no history still produces a question turn");
        String longHistory = "x".repeat(Grounded.MAX_HISTORY + 500);
        ok(Grounded.body("q", longHistory, "2026-12-31").length() < longHistory.length() + 2000,
                "a long history is cut, not sent whole");

        // shouldFallback(): the three ways a grounded answer is not an answer.
        ok(Grounded.shouldFallback(429, "quota"), "a 429 falls back");
        ok(Grounded.shouldFallback(500, "boom"), "a 500 falls back");
        ok(Grounded.shouldFallback(200, ""), "an empty answer falls back");
        ok(Grounded.shouldFallback(200, "   "), "a blank answer falls back");
        ok(Grounded.shouldFallback(0, "no response"), "no response falls back");
        ok(!Grounded.shouldFallback(200, "برشلونة كسب 2-1"), "a real answer does not fall back");

        // text(): the answer is read out of the candidate parts, not out of the instruction.
        String response = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"first part\"},{\"text\":\"second\"}]},"
                + "\"groundingMetadata\":{\"groundingChunks\":[{\"web\":{\"title\":\"Yoom7\",\"uri\":\"https://yoom7.com/a\"}}],"
                + "\"searchEntryPoint\":{\"renderedContent\":\"<div>x</div>\"}}}]}";
        ok(Grounded.text(response).equals("first part\nsecond"), "every text part of the answer is joined");
        ok(Grounded.text("{\"error\":{\"message\":\"bad\"}}").isEmpty(), "an error body has no answer in it");
        ok(Grounded.text("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"line\\nwith \\\"quotes\\\"\"}]}}]}")
                .equals("line\nwith \"quotes\""), "escapes in the answer are decoded");

        // sources(): title and uri from the grounding chunks.
        ok(Grounded.sources(response).equals("Yoom7 - https://yoom7.com/a"), "a source is title - uri");
        ok(Grounded.sources("{\"candidates\":[]}").isEmpty(), "no grounding metadata means no source line");
        ok(Grounded.hasEntryPoint(response), "a search entry point is noticed when Google sends one");
        ok(!Grounded.hasEntryPoint("{\"candidates\":[]}"), "and not invented when it does not");

        // The call itself: one reserve, the scrub first, the key only in the header.
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"), StandardCharsets.UTF_8);
        String grounded = model.substring(model.indexOf("public static Ground grounded("),
                model.indexOf("private static int groundedCount("));
        ok(grounded.contains("Outbound.text("), "the question and the history are scrubbed before the call");
        ok(count(grounded, "ledger.reserve(") == 1, "the ledger is reserved once for one grounded call");
        ok(count(grounded, "ledger.settle(") == 1, "and settled once");
        ok(count(grounded, "ledger.refund(") == 1, "and refunded when nothing came back");
        ok(grounded.contains("Prices.Tier.FREE"), "only a Free project may use it");
        ok(grounded.contains("generativelanguage.googleapis.com"), "only on Google's own endpoint");
        String net = Files.readString(Path.of("app/src/main/java/com/freeslide/Grounded.java"), StandardCharsets.UTF_8);
        ok(net.contains("setRequestProperty(\"x-goog-api-key\""), "the key travels in the header");
        ok(!net.contains("?key="), "the key is never put in the URL");

        System.out.println("  ok    grounded: body, escaping, fallbacks, answer and sources reading, one reserve");
        System.out.println("        " + checks + " checks");
    }

    static int count(String hay, String needle) {
        int n = 0, i = 0;
        while ((i = hay.indexOf(needle, i)) >= 0) {
            n++;
            i += needle.length();
        }
        return n;
    }
}
