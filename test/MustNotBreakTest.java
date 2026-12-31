import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The record of what each pass guarded, in the 100x skill's own layout: one file per kind of failure
 * under .100x/must-not-break/, each holding the failure, the expected result, the check that guards it,
 * and the failing run followed by the passing run.
 *
 * This fails when a kind file loses a field, names a check that does not exist, holds no failing
 * output, holds no passing output, or is not named in .100x/STATE.md. It cannot check that the
 * evidence is the right evidence; reading the file is what does that.
 */
public class MustNotBreakTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static final Path DIR = Path.of(".100x/must-not-break");
    static final Path STATE = Path.of(".100x/STATE.md");
    static final Pattern TEST_FILE = Pattern.compile("test/[A-Za-z0-9_]+\\.java|test\\.sh");

    public static void main(String[] args) throws Exception {
        ok(Files.isDirectory(DIR), ".100x/must-not-break/ exists");
        List<Path> kinds;
        try (Stream<Path> s = Files.list(DIR)) {
            kinds = s.filter(p -> p.toString().endsWith(".txt")).sorted().collect(Collectors.toList());
        }
        ok(!kinds.isEmpty(), "at least one kind of failure is recorded");

        String state = Files.readString(STATE, StandardCharsets.UTF_8);
        int passing = 0;
        for (Path kind : kinds) {
            String name = kind.getFileName().toString();
            List<String> lines = Files.readAllLines(kind, StandardCharsets.UTF_8);

            String failure = field(lines, "Failure:");
            ok(failure.length() >= 40, name + ": names the failure that would cost most ("
                    + failure.length() + " chars)");
            String expected = field(lines, "Expected result:");
            ok(expected.length() >= 40, name + ": states the expected result (" + expected.length() + " chars)");

            String check = first(lines, "Check:", TEST_FILE);
            ok(!check.isEmpty(), name + ": names the check that guards it, as a file under test/");
            ok(Files.exists(Path.of(check)), name + ": the check it names exists: " + check);

            long fails = lines.stream().filter(l -> l.contains("FAIL")).count();
            ok(fails >= 1, name + ": holds the failing output, not only a passing run (" + fails + " FAIL lines)");
            long oks = lines.stream().filter(l -> l.contains("ok    ") || l.contains("TESTS PASSED")).count();
            ok(oks >= 1, name + ": holds the passing run that followed, so the fix is on the record too");

            ok(state.contains(name), name + ": .100x/STATE.md names this kind, so no record is orphaned");
            passing++;
        }

        System.out.println("  ok    " + passing + " kind(s) under .100x/must-not-break/: each names a failure,"
                + " an expected result, a check that exists, the failing run and the passing run, and the"
                + " state file names it");
        System.out.println("        " + checks + " checks");
    }

    /** The value of a `Word:` line, up to a blank line or the next `Word:` field. */
    static String field(List<String> lines, String name) {
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (!line.startsWith(name)) continue;
            StringBuilder v = new StringBuilder(line.substring(name.length()).trim());
            for (int j = i + 1; j < lines.size(); j++) {
                String more = lines.get(j).trim();
                if (more.isEmpty() || more.matches("^[A-Z][A-Za-z ]{2,20}:.*")) break;
                v.append(' ').append(more);
            }
            return v.toString().trim();
        }
        return "";
    }

    static String first(List<String> lines, String name, Pattern shape) {
        Matcher m = shape.matcher(field(lines, name));
        return m.find() ? m.group() : "";
    }
}
