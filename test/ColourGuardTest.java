import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A colour literal outside the palette is a defect, so this fails when one appears.
 *
 * It scans the Java and the resource files the app draws with, and allows a literal only in the files
 * named here, each for a reason. The allow-list is checked in both directions: a file on the list that
 * has no literal any more is also a failure, so the list cannot rot into a set of stale exemptions.
 */
public class ColourGuardTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    /** The files that may hold a colour literal, and why. */
    static final String[][] ALLOWED = {
            {"app/src/main/java/com/freeslide/Tokens.java",
                    "the palette itself, in plain Java, so the contrast test can measure it; TokenTest fails if it drifts from the resources"},
            {"app/src/main/res/values/colors.xml",
                    "the light palette: this is where the token values live"},
            {"app/src/main/res/values-night/colors.xml",
                    "the dark palette: this is where the token values live"},
            {"app/src/main/res/drawable/ic_launcher_foreground.xml",
                    "the launcher icon, which must not change with the theme"},
            {"app/src/main/res/drawable/ic_stat.xml",
                    "the status bar icon, which Android draws in white and tints itself"},
    };

    static final java.util.regex.Pattern LITERAL =
            java.util.regex.Pattern.compile("#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?\\b");
    static final java.util.regex.Pattern JAVA_COLOUR =
            java.util.regex.Pattern.compile("Color\\.(rgb|argb|parseColor)\\s*\\(");
    /** An int literal with a full alpha byte is a colour too: 0xFFF97316 is as hardcoded as "#F97316". */
    static final java.util.regex.Pattern JAVA_INT_COLOUR =
            java.util.regex.Pattern.compile("0x[0-9A-Fa-f]{8}\\b");

    /** The named colours count too: Color.WHITE is as hardcoded as a hex string. Color.TRANSPARENT
     * is deliberately not on this list: it is the absence of a colour, not a value from the palette. */
    static final java.util.regex.Pattern JAVA_NAMED =
            java.util.regex.Pattern.compile("Color\\.(WHITE|BLACK|GRAY|LTGRAY|DKGRAY|RED|GREEN|BLUE|CYAN|MAGENTA|YELLOW)\\b");

    static List<Path> files() throws Exception {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.walk(Path.of("app/src/main/java"))) {
            out.addAll(s.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList()));
        }
        for (String dir : new String[]{"app/src/main/res/layout", "app/src/main/res/drawable",
                "app/src/main/res/values", "app/src/main/res/values-night"}) {
            try (Stream<Path> s = Files.walk(Path.of(dir))) {
                out.addAll(s.filter(p -> p.toString().endsWith(".xml")).collect(Collectors.toList()));
            }
        }
        return out;
    }

    static boolean allowed(String path) {
        for (String[] a : ALLOWED) if (a[0].equals(path)) return true;
        return false;
    }

    static String reasonFor(String path) {
        for (String[] a : ALLOWED) if (a[0].equals(path)) return a[1];
        return "";
    }

    public static void main(String[] a) throws Exception {
        List<Path> files = files();
        ok(files.size() > 20, "the scan found the source tree (" + files.size() + " files)");

        List<String> offenders = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (Path p : files) {
            String path = p.toString();
            String text = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
            boolean has = LITERAL.matcher(text).find() || JAVA_COLOUR.matcher(text).find()
                    || JAVA_NAMED.matcher(text).find()
                    || JAVA_INT_COLOUR.matcher(text).find();
            if (!has) continue;
            if (allowed(path)) {
                seen.add(path);
                ok(!reasonFor(path).isEmpty(), path + " is on the list with a reason");
            } else {
                offenders.add(path);
            }
        }

        ok(offenders.isEmpty(), "no colour literal outside the palette: " + offenders);

        // The list and the code agree in both directions.
        for (String[] entry : ALLOWED) {
            ok(seen.contains(entry[0]), "the allowed file still has a literal, so the exemption is not stale: "
                    + entry[0]);
        }

        // The checker can actually see a literal, so a pass means something.
        ok(LITERAL.matcher("android:textColor=\"#FF00FF\"").find(), "the literal pattern matches a colour");
        ok(JAVA_COLOUR.matcher("Color.parseColor(\"#fff\")").find(), "the Java pattern matches parseColor");
        ok(JAVA_NAMED.matcher("setTextColor(Color.WHITE)").find(), "the named pattern matches Color.WHITE");
        ok(JAVA_INT_COLOUR.matcher("int c = 0xFFF97316;").find(), "the int pattern matches an ARGB literal");
        ok(!LITERAL.matcher("@color/accent").find(), "a token reference is not a literal");

        System.out.println("ColourGuardTest ok: " + checks + " checks, " + files.size() + " files scanned, "
                + ALLOWED.length + " documented exceptions");
    }
}
