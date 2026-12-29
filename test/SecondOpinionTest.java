import com.freeslide.SecondOpinion;

/** The quick check is optional: running out of credits for it is not the task failing. */
public class SecondOpinionTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        check("no ledger is a known state", SecondOpinion.known("no credit ledger"), "treated as a fault");
        check("no credits for the second opinion is a known state",
                SecondOpinion.known("no credits for the second opinion"), "treated as a fault");
        check("an HTTP error is a real fault", !SecondOpinion.known("HTTP 500"), "treated as a state");
        check("an empty reason is not a known state", !SecondOpinion.known(""), "treated as a state");
        check("the line for no credits says the task carries on",
                SecondOpinion.line("no credits for the second opinion").contains("carries on"),
                SecondOpinion.line("no credits for the second opinion"));
        check("the line for no ledger says the same",
                SecondOpinion.line("no credit ledger").contains("carries on"),
                SecondOpinion.line("no credit ledger"));
        check("a fault keeps its own words", SecondOpinion.line("HTTP 500").contains("HTTP 500"),
                SecondOpinion.line("HTTP 500"));

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
