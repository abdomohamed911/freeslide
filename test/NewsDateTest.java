import com.freeslide.NewsDate;

import java.util.ArrayList;
import java.util.List;

/**
 * Feed dates.
 *
 * The failure this guards: a feed item with no readable date is treated as the newest thing, so a
 * two-year-old headline is shown as today's news. An unreadable date must be 0 and must sort last.
 */
public class NewsDateTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        // The day and the words are printed in the phone's zone, so the test fixes the zone rather than
        // depending on where it runs: the same suite has to pass in Cairo and in Kiritimati.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        long a = NewsDate.parse("Wed, 30 Dec 2026 21:05:00 GMT");
        long b = NewsDate.parse("Wed, 30 Dec 2026 22:05:00 +0100");
        ok(a > 0, "RFC 1123 with a name zone parses");
        ok(b > 0, "RFC 1123 with a numeric zone parses");
        ok(a == b, "the same instant in two zones is the same number");
        ok(NewsDate.parse("2026-12-30T21:05:00Z") > 0, "an ISO date parses");
        ok(NewsDate.parse("30 Dec 2026 21:05:00 +0000") > 0, "a date with no weekday parses");
        ok(NewsDate.parse("") == 0, "an empty date is 0");
        ok(NewsDate.parse(null) == 0, "a missing date is 0");
        ok(NewsDate.parse("last Tuesday") == 0, "words are 0, not a guess");
        ok(NewsDate.parse("Wed, 32 Dec 2026 21:05:00 GMT") == 0, "an impossible day is 0");
        ok(NewsDate.parse("Wed, 30 Dec 2026 25:05:00 GMT") == 0, "an impossible hour is 0");

        ok(NewsDate.day(0).isEmpty(), "no date, no day");
        ok(NewsDate.day(a).equals("2026-12-30"), "a date prints as a day");
        ok(!NewsDate.spoken(a).isEmpty(), "and in words for the chat");

        // Newest first, undated last, stable.
        List<long[]> items = new ArrayList<>();
        items.add(new long[]{3, 100});   // oldest, dated
        items.add(new long[]{1, 0});     // undated
        items.add(new long[]{2, 900});   // newest, dated
        items.add(new long[]{4, 0});     // undated
        NewsDate.sortNewestFirst(items, x -> x[1]);
        ok(items.get(0)[0] == 2, "the newest dated item comes first");
        ok(items.get(1)[0] == 3, "then the older dated one");
        ok(items.get(2)[0] == 1 && items.get(3)[0] == 4, "undated items go last, in their own order");

        List<long[]> none = new ArrayList<>();
        none.add(new long[]{1, 0});
        none.add(new long[]{2, 0});
        NewsDate.sortNewestFirst(none, x -> x[1]);
        ok(none.get(0)[0] == 1 && none.get(1)[0] == 2, "with no dates at all the order is left alone");

        System.out.println("  ok    feed dates: RFC 1123, ISO, junk as 0, newest first with undated last");
        System.out.println("        " + checks + " checks");
    }
}
