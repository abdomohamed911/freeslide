import com.freeslide.Convo;
import com.freeslide.Msg;

import java.util.ArrayList;
import java.util.List;

/**
 * Plain-Java checks for the conversation logic. No Android, no libraries: test.sh compiles the two
 * classes this needs with javac and runs main.
 */
public final class ConvoTest {

    private static int failed = 0;
    private static int passed = 0;

    public static void main(String[] args) {
        taskSurvivesThirtySteps(false);
        taskSurvivesThirtySteps(true);
        observationNamesTheGoal();
        stepsAreStillTrimmed();
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    /** The task is pinned: thirty steps, with or without chat history, must not lose it. */
    private static void taskSurvivesThirtySteps(boolean withHistory) {
        String name = "task survives 30 steps " + (withHistory ? "with history" : "without history");
        List<Msg> msgs = new ArrayList<>();
        msgs.add(new Msg("system", "SYSTEM PROMPT", null));
        if (withHistory) msgs.add(new Msg("user", "EARLIER LINES OF THIS CHAT", null));
        msgs.add(new Msg("user", "TASK: open notes and write the interview is tomorrow", null));
        if (withHistory) msgs.add(new Msg("user", "LESSONS FROM EARLIER TASKS", null));
        int header = msgs.size();
        for (int step = 0; step < 30; step++) {
            msgs.add(new Msg("user", "observation of step " + step, null));
            msgs.add(new Msg("assistant", "press " + step, null));
            Convo.trim(msgs, header);
        }
        String all = join(msgs);
        check(name, all.contains("TASK: open notes and write the interview is tomorrow"),
                "the task is still in the conversation");
        check(name, all.contains("SYSTEM PROMPT"), "the system prompt is still there");
        if (withHistory) check(name, all.contains("LESSONS FROM EARLIER TASKS"), "the lessons are still there");
        check(name, msgs.size() <= Convo.KEEP + 1, "the conversation stayed bounded (" + msgs.size() + " messages)");
    }

    /** Every step must be told the goal again, so a trimmed conversation cannot lose it. */
    private static void observationNamesTheGoal() {
        String out = Convo.observation("write the interview is tomorrow", "screen: Notes, Tasks");
        check("observation names the goal", out.contains("write the interview is tomorrow"),
                "the goal appears in the observation");
        check("observation keeps the screen", out.contains("screen: Notes, Tasks"), "the screen text is still there");
    }

    /** The trim must still do its job: old steps get shorter, and the list stays bounded. */
    private static void stepsAreStillTrimmed() {
        List<Msg> msgs = new ArrayList<>();
        msgs.add(new Msg("system", "SYSTEM PROMPT", null));
        msgs.add(new Msg("user", "TASK: do the thing", null));
        int header = msgs.size();
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 2000; i++) big.append('x');
        for (int step = 0; step < 8; step++) {
            msgs.add(new Msg("user", big.toString(), null));
            msgs.add(new Msg("assistant", "press " + step, null));
        }
        Convo.trim(msgs, header);
        boolean anyCut = false;
        for (Msg m : msgs) if (m.text != null && m.text.contains("(older step, cut)")) anyCut = true;
        check("old steps are shortened", anyCut, "a long old step was shortened");
        check("old steps are shortened", msgs.size() <= Convo.KEEP + 1, "the list stayed bounded");
    }

    private static void check(String test, boolean ok, String what) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + test + ": " + what);
        } else {
            failed++;
            System.out.println("  FAIL  " + test + ": " + what);
        }
    }

    private static String join(List<Msg> msgs) {
        StringBuilder sb = new StringBuilder();
        for (Msg m : msgs) sb.append(m.text == null ? "" : m.text).append('\n');
        return sb.toString();
    }
}
