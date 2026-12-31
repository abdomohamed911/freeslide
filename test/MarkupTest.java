import com.freeslide.Markup;

/**
 * The little formatting a chat answer may carry.
 *
 * The failure this guards: the markers are drawn as raw stars and addresses, or the spans point at the
 * wrong letters because the markers were removed after the offsets were worked out.
 */
public class MarkupTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        Markup.Rendered r = Markup.render("**Barcelona** won 2-1");
        ok(r.text.equals("Barcelona won 2-1"), "the stars are gone from what is drawn");
        ok(r.spans.size() == 1, "one bold span");
        ok(r.spans.get(0).start == 0 && r.spans.get(0).end == 9, "the span covers exactly the bold word");
        ok(r.text.substring(r.spans.get(0).start, r.spans.get(0).end).equals("Barcelona"), "and it points at the word");

        Markup.Rendered mid = Markup.render("they won, **again**, at home");
        ok(mid.text.equals("they won, again, at home"), "a bold word in the middle is unwrapped");
        ok(mid.text.substring(mid.spans.get(0).start, mid.spans.get(0).end).equals("again"), "and its span is in the right place");

        Markup.Rendered link = Markup.render("read it: https://yoom7.com/a?b=1 ok");
        ok(link.spans.size() == 1 && link.spans.get(0).kind == Markup.LINK, "an address becomes a link span");
        ok(link.spans.get(0).url.equals("https://yoom7.com/a?b=1"), "the address is kept as the target");
        ok(link.text.substring(link.spans.get(0).start, link.spans.get(0).end).equals("https://yoom7.com/a?b=1"),
                "the link span points at the address in the drawn text");

        ok(Markup.render("**unclosed").text.equals("**unclosed"), "an unclosed bold marker is left as typed");
        ok(Markup.render("2 * 3 = 6").text.equals("2 * 3 = 6"), "a single star is not a marker");
        ok(Markup.render(null).text.isEmpty(), "null draws nothing");

        ok(Markup.isRtl("ماتش برشلونة الاخير ايه"), "Arabic is right to left");
        ok(!Markup.isRtl("what is the last match"), "English is not");
        ok(!Markup.isRtl("Barcelona 2-1 برشلونة"), "a mostly Latin line stays left to right");
        ok(Markup.bullets("- one\n- two\nplain") == 2, "bullet lines are counted");

        System.out.println("  ok    markup: bold, links, unclosed markers, right-to-left, bullets");
        System.out.println("        " + checks + " checks");
    }
}
