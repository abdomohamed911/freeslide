import com.freeslide.NewsDate;
import com.freeslide.ResultLines;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The date on a search result is when the article was published, not when the thing happened.
 *
 * The failure this guards, from his phone: the app answered 29 December for a match played on
 * 25 November, because the article carrying the result was published on 29 December. A publish date
 * must never be presented as the date of an event.
 */
public class ResultLinesTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        long published = NewsDate.parse("Tue, 29 Dec 2026 09:00:00 GMT");
        String line = ResultLines.line(1, "Barcelona 3-0 Real Sociedad, 25 November", "https://yoom7.com/a", "", published);
        ok(line.startsWith("1. Barcelona 3-0 Real Sociedad, 25 November"), "the title is the first thing on the line");
        ok(line.contains("https://yoom7.com/a"), "then the address");
        ok(line.contains("(article published 29 Dec 2026)"), "the date is labelled as the article's publish date");
        ok(!line.contains("(29 Dec 2026)"), "it is never shown as a bare date that could be read as the event date");
        ok(line.contains("25 November"), "the event date in the title is left alone");

        ok(!ResultLines.line(1, "No date", "https://x.test", "", 0).contains("article published"),
                "a result with no date carries no date label");
        ok(ResultLines.line(2, "t", "", "Yoom7", 0).endsWith("t - Yoom7"), "a publisher stands in when there is no address");
        ok(ResultLines.line(3, "", "", "", 0).startsWith("3. (no title)"), "an empty title does not leave a hole");

        // The prompt says what the date is, in the words he wrote.
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"), StandardCharsets.UTF_8);
        ok(model.contains("That is when the article was PUBLISHED, not when an event happened"),
                "the prompt says the date is a publish date, not an event date");
        ok(model.contains("give an event date only if the text itself states it"),
                "and forbids giving an event date the text does not state");
        ok(model.contains("ResultLines.line("), "and the result line is the one this test covers");

        System.out.println("  ok    result lines: the publish date is labelled, never passed off as the event date");
        System.out.println("        " + checks + " checks");
    }
}
