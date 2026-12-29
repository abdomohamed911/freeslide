package com.freeslide;

/**
 * Why the second opinion did not answer, and whether that is the task's problem.
 *
 * It is not. The quick check is optional: it is a second pair of eyes on the same screen, and when it
 * cannot run because there is no credit ledger or no credits left, the task carries on under exactly the
 * same safety rules. Those two are states, not faults, and they must never be reported as a failure of
 * the task itself.
 */
public final class SecondOpinion {

    private SecondOpinion() {
    }

    /** True when the message is a known state rather than a fault. */
    public static boolean known(String message) {
        if (message == null) return false;
        String m = message.trim();
        return m.equals("no credit ledger") || m.equals("no credits for the second opinion");
    }

    /** What the journal says about it, in plain words. */
    public static String line(String message) {
        if ("no credit ledger".equals(message)) {
            return "the quick check did not run: there is no readable credit ledger, so it is skipped. "
                    + "The task carries on under the same safety rules";
        }
        if ("no credits for the second opinion".equals(message)) {
            return "the quick check did not run: no credits are left for a second opinion, so it is skipped. "
                    + "The task carries on under the same safety rules";
        }
        return "the quick check did not run: " + (message == null ? "no reason given" : message);
    }
}
