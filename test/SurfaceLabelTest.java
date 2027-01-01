import com.freeslide.AgentState;
import com.freeslide.AgentState.S;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Every visible surface shows one state. The notification, the call screen and the run card all read the same label, so
 * a screen cannot say "working" while the run is waiting on a person.
 */
public class SurfaceLabelTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        ok(AgentState.surface(S.AUTONOMOUS, "").equals("working"), "a working run says working");
        ok(AgentState.surface(S.WAITING_FOR_SYSTEM_OR_USER, "Android is asking about sharing your screen")
                        .startsWith("waiting for you · "),
                "a waiting run says waiting, then the detail");
        ok(AgentState.surface(S.VERIFIED_COMPLETE, "done: returned to the Android home screen")
                        .equals("done: returned to the Android home screen"),
                "a done line is not prefixed with the word twice");
        ok(AgentState.surface(S.APPROVAL_REQUIRED, "").equals("needs your answer"), "an approval says so");

        String service = Files.readString(Path.of("app/src/main/java/com/freeslide/SessionService.java"),
                StandardCharsets.UTF_8);
        ok(service.contains("AgentState.surface(Journal.agent"), "the finished notice reads the state");
        ok(service.contains("setContentText(AgentState.label(Journal.agent))"),
                "the plain notice is the state's own label");
        ok(service.contains("AgentState.label(Journal.agent)"), "the rich notice names the state");

        String call = Files.readString(Path.of("app/src/main/java/com/freeslide/SessionActivity.java"),
                StandardCharsets.UTF_8);
        ok(call.contains("AgentState.label(Journal.agent)"), "the call screen reads the run's state");
        ok(call.contains("Journal.agent == AgentState.S.AUTONOMOUS"), "only an autonomous run shows the call's own word");

        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/Journal.java"),
                StandardCharsets.UTF_8);
        ok(main.contains("public static volatile AgentState.S agent"), "there is one field to read");
        System.out.println("SurfaceLabelTest: " + checks + " checks ok");
    }
}
