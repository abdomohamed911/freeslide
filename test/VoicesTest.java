import com.freeslide.Voices;

/** The documented voices, the picker's commit rule, and the payload that carries the choice. */
public class VoicesTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Voices.count() == 30, "there are thirty documented voices");
        ok(Voices.name(0).equals("Zephyr"), "the first is Zephyr");
        ok(Voices.description(0).equals("Bright"), "with its documented description");
        ok(Voices.valid("Aoede"), "a documented name is valid");
        ok(!Voices.valid("Aria"), "a name Google does not document is not valid");
        ok(!Voices.valid(""), "an empty name is not valid");
        ok(!Voices.valid(null), "no name is not valid");
        ok(Voices.indexOf("Aoede") == 12, "a name maps to its place in the list");
        ok(Voices.indexOf("nothing") == Voices.DEFAULT_INDEX, "an unknown name falls back to the default");
        ok(Voices.name(99).isEmpty(), "an index past the end has no name");

        // Every name is distinct, so the pager cannot show the same voice twice.
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < Voices.count(); i++) ok(seen.add(Voices.name(i)), "the name " + Voices.name(i) + " is unique");
        ok(seen.size() == 30, "and there are thirty of them");

        // Dragging previews the neighbouring page.
        ok(Voices.preview(3, -500f, 1000f) == 4, "dragging left previews the next page");
        ok(Voices.preview(3, 500f, 1000f) == 2, "dragging right previews the previous page");
        ok(Voices.preview(0, 500f, 1000f) == 0, "there is nothing before the first page");
        ok(Voices.preview(29, -500f, 1000f) == 29, "and nothing after the last");
        ok(Voices.preview(5, 0f, 1000f) == 5, "no drag previews the same page");
        ok(Voices.preview(5, -100f, 0f) == 5, "no width previews the same page");

        // Releasing past 40% or with a fling commits; anything else restores.
        ok(Voices.released(3, 4, -500f, 0f, 1000f) == 4, "a drag past 40% commits the previewed page");
        ok(Voices.released(3, 4, -200f, 0f, 1000f) == 3, "a short drag restores the page it started on");
        ok(Voices.released(3, 4, -100f, 1200f, 1000f) == 4, "a fling commits even when short");
        ok(Voices.released(3, 4, -100f, 300f, 1000f) == 3, "a slow short drag restores");
        ok(Voices.released(3, 2, 500f, 0f, 1000f) == 2, "dragging the other way commits that page too");

        // The payload is exactly the shape Google documents, and empty when nothing is chosen.
        ok(Voices.setupJson("Aoede").equals(
                "{\"voiceConfig\":{\"prebuiltVoiceConfig\":{\"voiceName\":\"Aoede\"}}}"),
                "the setup carries the documented shape");
        ok(Voices.setupJson("").isEmpty(), "no voice means no speech configuration at all");
        ok(Voices.setupJson("Aria").isEmpty(), "an undocumented name is never sent");

        System.out.println("VoicesTest ok: " + checks + " checks");
    }
}
