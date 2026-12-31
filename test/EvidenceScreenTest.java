import com.freeslide.Evidence;
import java.util.Arrays;
import java.util.List;

/**
 * The bubble said "On screen: Add timer, Alarms, Alarms" while the phone was on the timers list with 04:45
 * counting down. It was printing the strongest change of the run, from a step in the middle, and printing one
 * row twice. The line has to be rows that are on the screen the run ended on, each once (Report.distinct removes
 * the repeats; it is Android-bound and covered by the build rather than here).
 */
public class EvidenceScreenTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static void eq(String want, String got, String what) {
        checks++;
        if (!want.equals(got)) throw new AssertionError(what + ": wanted \"" + want + "\" got \"" + got + "\"");
    }

    public static void main(String[] a) {
        List<String> timers = Arrays.asList(
                "#1 [Button] \"1m\" clickable in the keypad",
                "#2 [Button] \"5m\" clickable in the keypad",
                "#3 [TextView] \"04:45\" in the timers list",
                "#4 [Button] \"Start\" clickable in the keypad");
        eq("1m, 5m, 04:45", Evidence.onScreen(timers), "the rows on the screen now, values first");

        eq("", Evidence.onScreen(null), "no screen, no line");
        eq("", Evidence.onScreen(Arrays.<String>asList()), "an empty screen says nothing");

        // A screen with no numbers still says what is on it, without repeats.
        List<String> plain = Arrays.asList(
                "#1 [Button] \"Alarms\" clickable", "#2 [Button] \"Alarms\" clickable",
                "#3 [Button] \"Clock\" clickable");
        eq("Alarms, Clock", Evidence.onScreen(plain), "plain rows once each, in reading order");


        System.out.println("EvidenceScreenTest ok: " + checks + " checks");
    }
}
