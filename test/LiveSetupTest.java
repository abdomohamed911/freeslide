import com.freeslide.Language;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Live voice died on the first frame on the owner's phone: "Unknown name speechConfig at 'setup': Cannot find field".
 * The setup level has no speechConfig in the current schema; it belongs inside generationConfig. And the voice
 * instruction said both "Speak his language" and "Answer in English and nothing else".
 */
public class LiveSetupTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String live = Files.readString(Path.of("app/src/main/java/com/freeslide/Live.java"),
                StandardCharsets.UTF_8);

        ok(live.contains("gen.put(\"speechConfig\""), "speechConfig sits inside generationConfig");
        ok(!live.contains("setup.put(\"speechConfig\""), "and not at the setup level, where the server refuses it");
        ok(live.contains("setup.put(\"generationConfig\", gen)"), "the generation config is still sent");
        ok(live.contains("\"models/\" + MODEL") && live.contains("\"gemini-live-1\""),
                "the model is the Live model gemini-live-1");
        ok(!live.contains("Speak his language"), "the prompt no longer tells it to speak his language");

        String told = Language.instruction("ar-EG");
        ok(told.contains("English and nothing else"), "the instruction says English and nothing else");
        ok(told.contains("ar-EG"), "and still names the phone's own language");

        System.out.println("LiveSetupTest ok: " + checks + " checks");
    }
}
