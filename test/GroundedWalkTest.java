/**
 * On a device the grounded walk stopped at the first candidate: gemini-3.5-flash-lite answered 429 and the app
 * fell back to web search with two working models never asked. Each model has its own availability and its own
 * allowance, so a 429 is a reason to ask the next one.
 */
public class GroundedWalkTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(com.freeslide.Grounded.first().equals("gemini-3.5-flash-lite"), "the walk starts at the first candidate");
        ok(com.freeslide.Grounded.candidates() == 3, "three models are in the walk");

        // The device's own case: 429 on the first candidate goes on to the second, not to the fallback.
        String next = com.freeslide.Grounded.after("gemini-3.5-flash-lite", 429);
        ok(next.equals("gemini-2.5-flash-lite"), "a 429 moves to the next model");
        ok(com.freeslide.Grounded.after("gemini-2.5-flash-lite", 429).equals("gemini-2.5-flash"),
                "a second 429 moves to the third");
        ok(com.freeslide.Grounded.after("gemini-2.5-flash", 429).isEmpty(), "the last model ends the walk");

        // A model that is not there, a dropped connection and a server error are all worth the next model.
        ok(com.freeslide.Grounded.after("gemini-3.5-flash-lite", 404).equals("gemini-2.5-flash-lite"),
                "a 404 moves on");
        ok(com.freeslide.Grounded.after("gemini-3.5-flash-lite", 0).equals("gemini-2.5-flash-lite"),
                "no response moves on");
        ok(com.freeslide.Grounded.after("gemini-3.5-flash-lite", 503).equals("gemini-2.5-flash-lite"),
                "a server error moves on");

        // A request that is wrong is not asked again of another model: that only spends his allowance.
        ok(com.freeslide.Grounded.after("gemini-3.5-flash-lite", 400).isEmpty(), "a 400 does not move on");
        ok(com.freeslide.Grounded.after("gemini-3.5-flash-lite", 403).isEmpty(), "a 403 does not move on");
        ok(!com.freeslide.Grounded.retryable(400), "a 400 is not retryable");
        ok(com.freeslide.Grounded.retryable(429), "a 429 is retryable");

        System.out.println("GroundedWalkTest: " + checks + " checks ok");
    }
}
