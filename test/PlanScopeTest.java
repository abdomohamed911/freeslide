import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Two timer tasks in a row wandered into Chrome and the app drawer and ended on the no-progress guard. Starting
 * a timer is the simplest task this app will get. The instructions allowed it: the sixth way of getting
 * something done included "a different app that does the same job", with nothing saying to stay in the app the
 * task names.
 */
public class PlanScopeTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String runner = Files.readString(Path.of("app/src/main/java/com/freeslide/Runner.java"),
                StandardCharsets.UTF_8);
        ok(runner.contains("The app the task names is where the work happens"), "the instructions say where the work is");
        ok(runner.contains("Open it and stay in it"), "and to stay there");
        ok(runner.contains("Do not open the browser to"), "the browser is named");
        ok(runner.contains("look up how to do something inside an app"),
                "the browser is not a way to learn how to use an app");
        ok(runner.contains("do not walk the app drawer to explore"), "the drawer is not a place to explore");
        ok(runner.contains("only when the named app cannot do the job at all"),
                "a different app is the last resort, not a sixth option of equal weight");
        ok(runner.contains("5 a different app, and "), "the fifth way is now conditional");
        ok(runner.contains("If no app is named, use apps text once"), "and what to do when no app is named");

        System.out.println("PlanScopeTest ok: " + checks + " checks");
    }
}
