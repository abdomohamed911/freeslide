import com.freeslide.Tokens;
import java.nio.file.Files;
import java.nio.file.Path;

/** The tokens have to be readable, and the palette the app draws with has to be the one tested. */
public class TokenTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static void contrastPair(String theme, String fg, String bg, String what) {
        double c = Tokens.contrast(fg, bg);
        ok(c >= 4.5, theme + ": " + what + " is " + String.format("%.2f", c) + ":1, under 4.5:1");
    }

    static void palette(String theme, Tokens.Palette p) {
        contrastPair(theme, p.text, p.bg, "text on bg");
        contrastPair(theme, p.text, p.surface, "text on surface");
        contrastPair(theme, p.text, p.surface2, "text on surface_2");
        contrastPair(theme, p.textDim, p.bg, "text_dim on bg");
        contrastPair(theme, p.accent, p.bg, "accent on bg");
        contrastPair(theme, p.danger, p.bg, "danger on bg");
        contrastPair(theme, p.good, p.bg, "good on bg");
        contrastPair(theme, p.warn, p.bg, "warn on bg");
    }

    static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Path.of(path)), java.nio.charset.StandardCharsets.UTF_8);
    }

    public static void main(String[] a) throws Exception {
        palette("light", Tokens.LIGHT);
        palette("dark", Tokens.DARK);

        // The palette in the resources is the palette this test measured.
        String light = read("app/src/main/res/values/colors.xml");
        String dark = read("app/src/main/res/values-night/colors.xml");
        String[][] pairs = {
                {"bg", Tokens.LIGHT.bg, Tokens.DARK.bg},
                {"surface", Tokens.LIGHT.surface, Tokens.DARK.surface},
                {"surface_2", Tokens.LIGHT.surface2, Tokens.DARK.surface2},
                {"text", Tokens.LIGHT.text, Tokens.DARK.text},
                {"text_dim", Tokens.LIGHT.textDim, Tokens.DARK.textDim},
                {"line", Tokens.LIGHT.line, Tokens.DARK.line},
                {"accent", Tokens.LIGHT.accent, Tokens.DARK.accent},
                {"danger", Tokens.LIGHT.danger, Tokens.DARK.danger},
                {"good", Tokens.LIGHT.good, Tokens.DARK.good},
                {"warn", Tokens.LIGHT.warn, Tokens.DARK.warn},
        };
        for (String[] p : pairs) {
            String l = "<color name=\"" + p[0] + "\">" + p[1] + "</color>";
            String d = "<color name=\"" + p[0] + "\">" + p[2] + "</color>";
            ok(light.contains(l), "values/colors.xml has " + p[0] + " " + p[1]);
            ok(dark.contains(d), "values-night/colors.xml has " + p[0] + " " + p[2]);
        }

        // A contrast function that says everything passes would pass this test for nothing.
        ok(Tokens.contrast("#000000", "#FFFFFF") > 20.9, "black on white is about 21:1");
        ok(Tokens.contrast("#777777", "#777777") < 1.01, "a colour on itself is 1:1");

        System.out.println("TokenTest ok: " + checks + " checks");
    }
}
