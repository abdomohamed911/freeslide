import com.freeslide.Version;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * .100x/STATE.md is what a different run reads before it touches anything. This fails when it stops
 * being usable: no stage, no next step, no risks, the wrong branch or version, or a file older than
 * the last commit that changed the app, which is the same as a state file that describes work that
 * has already moved on.
 */
public class StateDocTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static final Path STATE = Path.of(".100x/STATE.md");

    public static void main(String[] args) throws Exception {
        ok(Files.exists(STATE), ".100x/STATE.md exists, because the next run reads it first");
        List<String> lines = Files.readAllLines(STATE, StandardCharsets.UTF_8);
        ok(lines.size() >= 15, ".100x/STATE.md is a real state file, not a placeholder (" + lines.size() + " lines)");

        String text = String.join("\n", lines);
        ok(text.contains(Version.NAME),
                ".100x/STATE.md names the version the code is actually at (" + Version.NAME + ")");
        ok(text.contains("feature/ui-chatgpt"),
                ".100x/STATE.md names the branch the work is on");

        String stage = field(lines, "Stage:");
        ok(stage.length() >= 20, "Stage: says where the work is, in a sentence (" + stage.length() + " chars)");

        String next = field(lines, "Next step:");
        ok(next.length() >= 20, "Next step: says the next concrete action (" + next.length() + " chars)");
        ok(!next.toLowerCase().contains("tbd") && !next.toLowerCase().contains("todo"),
                "Next step: is an action, not a placeholder");

        List<String> risks = section(lines, "## Risks");
        ok(risks.size() >= 3, "## Risks lists the open risks (" + risks.size() + " lines)");

        long commit = lastAppCommit();
        long modified = Files.getLastModifiedTime(STATE).toMillis() / 1000L;
        ok(modified >= commit,
                ".100x/STATE.md is newer than the last commit that changed the app (state "
                        + modified + " vs commit " + commit + "); a stale state file is a run working"
                        + " from a stage that has moved on");

        System.out.println("  ok    .100x/STATE.md: stage, next step, " + risks.size()
                + " risk lines, at version " + Version.NAME + ", newer than the last app commit");
        System.out.println("        " + checks + " checks");
    }

    /** The value of a `Word:` line, or empty when the line is missing or blank. */
    static String field(List<String> lines, String name) {
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (!line.startsWith(name)) continue;
            StringBuilder v = new StringBuilder(line.substring(name.length()).trim());
            // A value may wrap onto the next line; it ends at a blank line or the next `Word:` field.
            for (int j = i + 1; j < lines.size(); j++) {
                String more = lines.get(j).trim();
                if (more.isEmpty() || more.matches("^[A-Z][A-Za-z ]{2,20}:.*")) break;
                v.append(' ').append(more);
            }
            return v.toString().trim();
        }
        return "";
    }

    /** The non-empty lines after a heading, up to the next heading. */
    static List<String> section(List<String> lines, String heading) {
        List<String> out = new ArrayList<>();
        boolean in = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("## ")) {
                in = line.equalsIgnoreCase(heading);
                continue;
            }
            if (in && !line.isEmpty()) out.add(line);
        }
        return out;
    }

    /**
     * When the app last changed, in seconds. Read from git rather than from file times, because a
     * clone gives every file the checkout time and the comparison would say nothing.
     */
    static long lastAppCommit() throws Exception {
        ProcessBuilder pb = new ProcessBuilder("git", "log", "-1", "--format=%ct", "--",
                "app/src/main/java", "app/src/main/res");
        pb.redirectErrorStream(true);
        Process p = pb.start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (!p.waitFor(60, TimeUnit.SECONDS) || p.exitValue() != 0) {
            throw new IOException("could not read git history: " + out);
        }
        if (out.isEmpty()) {
            // No commit has touched the app yet; nothing can be stale against it.
            return 0L;
        }
        return Long.parseLong(out.split("\\s+")[0]);
    }
}
