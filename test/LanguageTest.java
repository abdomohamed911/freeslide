import com.freeslide.Language;

/**
 * The live call answered a person in Polish who never chose Polish. Nothing pinned the language, so the
 * model guessed from the room. These checks pin it to the phone's own language.
 */
public class LanguageTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(Language.code("en-US").equals("en-US"), "a plain tag is kept");
        ok(Language.code("en_US").equals("en-US"), "an underscore tag is normalised");
        ok(Language.code("ar-eg").equals("ar-EG"), "the region is upper case");
        ok(Language.code("ar").equals("ar"), "a language with no region is kept");
        ok(Language.code("").equals(Language.DEFAULT), "no tag falls back");
        ok(Language.code(null).equals(Language.DEFAULT), "a null tag falls back");

        ok(Language.name("en-US").equals("English"), "the name of en-US is English");
        ok(Language.name("pl-PL").equals("Polish"), "the name of pl-PL is Polish");
        ok(Language.name("ar-EG").equals("Arabic"), "the name of ar-EG is Arabic");

        String line = Language.instruction("pl-PL");
        ok(line.contains("Polish"), "the instruction names the language: " + line);
        ok(line.contains("pl-PL"), "the instruction carries the code");
        ok(line.contains("English and nothing else"),
                "the instruction answers in English only, which is what he asked for: " + line);
        ok(line.contains("only if he asks"), "it changes only when the owner asks");

        String speech = Language.speechJson("{\"voiceConfig\":{\"prebuiltVoiceConfig\":{\"voiceName\":\"Puck\"}}}",
                "en-US");
        ok(speech.startsWith("{\"languageCode\":\"en-US\","), "the speech config carries the language first");
        ok(speech.contains("voiceName"), "the voice survives");
        ok(speech.endsWith("}}"), "the JSON closes properly");
        ok(Language.speechJson("", "en-GB").equals("{\"languageCode\":\"en-GB\"}"), "no voice still pins the language");

        System.out.println("LanguageTest ok: " + checks + " checks");
    }
}
