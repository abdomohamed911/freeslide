package com.freeslide;

import java.util.Locale;

/**
 * What actually happened to an action, in one word rather than a sentence.
 *
 * The model used to get prose back ("pressed 5 (screen changed)") and had to guess whether that meant it
 * worked. Five outcomes are enough to act on, and they can be counted in the journal, which prose cannot.
 */
public final class Outcome {

    public enum Kind { SUCCESS, FAILED, UNCERTAIN, TIMED_OUT, CANCELLED }

    /** Read the app's own result line and say which of the five it is. */
    public static Kind classify(String result) {
        if (result == null || result.trim().isEmpty()) return Kind.UNCERTAIN;
        String r = result.trim().toLowerCase(Locale.US);
        if (r.startsWith("denied:") || r.startsWith("hard:") || r.startsWith("error:")
                || r.startsWith("failed")) {
            return Kind.FAILED;
        }
        if (r.startsWith("confirm:")) return Kind.CANCELLED;
        // "done" and "fail" are the model's own ending, not a screen action with a result to read. They used to
        // fall through to the last line and come back UNCERTAIN, so a clean run reported "done ... UNCERTAIN" and
        // every action line on the card said COMPLETED UNCERTAIN. A finish is not an unknown.
        if (r.equals("done")) return Kind.SUCCESS;
        // A plan line and a note are not screen actions with a result to read. They were falling through to
        // UNCERTAIN, and because the quick check was being skipped for want of credits the whole card read
        // UNCERTAIN for a run that had done exactly what it said.
        if (r.equals("plan set") || r.equals("noted")) return Kind.SUCCESS;
        if (r.equals("fail")) return Kind.FAILED;
        if (r.contains("timed out") || r.contains("no answer") || r.contains("did not answer")) {
            return Kind.TIMED_OUT;
        }
        if (r.startsWith("cancelled") || r.startsWith("stopped") || r.startsWith("nothing to stop")) {
            return Kind.CANCELLED;
        }
        // A dispatch that was accepted but moved nothing: it may be a no-op, it may be a miss. Saying
        // SUCCESS here is how an app reports work it did not do.
        // "Already in that state" is a success, and it has to be read before the no-change rule below.
        if (r.contains("already selected") || r.contains("already in that state")) return Kind.SUCCESS;
        if (r.contains("no change") || r.contains("not go through") || r.contains("nothing readable")) {
            return Kind.UNCERTAIN;
        }
        // "opened X but the screen is still Y" is the app saying it did not get there. A gesture is not
        // progress, and this is the one place the open's own words say which it was.
        if (r.contains("but the screen is still") || r.contains("did not reach")) return Kind.UNCERTAIN;
        if (r.startsWith("pressed") || r.startsWith("typed") || r.startsWith("opened")
                || r.startsWith("waited") || r.startsWith("scrolled") || r.startsWith("dragged")
                || r.startsWith("read") || r.startsWith("screen read") || r.startsWith("app ")
                || r.contains("screen changed")) {
            return Kind.SUCCESS;
        }
        return Kind.UNCERTAIN;
    }

    /** The result as the model reads it, with the verdict in front of it. */
    public static String tagged(String result) {
        String body = result == null ? "" : result;
        return classify(body) + ": " + body;
    }

    private Outcome() {
    }
}
