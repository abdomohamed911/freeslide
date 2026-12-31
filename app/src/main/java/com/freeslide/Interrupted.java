package com.freeslide;

/**
 * What is left when the app is closed in the middle of a run.
 *
 * A force-stop takes the process, the run and the reply with it: the owner came back to his own line
 * and nothing else, and the chip said idle. The checkpoint on disk already holds where the run got to,
 * so the app can say what happened instead of starting from a blank screen. This class decides when to
 * say it and what it says; it is plain Java so both are tested without a phone.
 */
public final class Interrupted {

    private Interrupted() {
    }

    /** True when a run that never finished is on disk, nothing is running now, and the note is not stale. */
    public static boolean worth(Checkpoint.Saved saved, boolean running, long nowMs) {
        if (saved == null || running) return false;
        if (saved.goal.trim().isEmpty()) return false;
        return !saved.stale(nowMs);
    }

    /** The line the chat gets in place of the reply that never came. */
    public static String line(Checkpoint.Saved saved) {
        StringBuilder sb = new StringBuilder("Interrupted: the app was closed while this was running");
        if (saved.step > 0) sb.append(", at step ").append(saved.step);
        if (!saved.lastConfirmed.trim().isEmpty()) {
            sb.append(". The last action confirmed was ").append(oneLine(saved.lastConfirmed));
        }
        if (saved.hasPending()) {
            sb.append(". One action was in flight when it stopped, so whether it happened is unknown: ")
                    .append(oneLine(saved.pending));
        }
        sb.append(". Resume carries on from there; Stop leaves it where it is.");
        return sb.toString();
    }

    /** The line under the goal on the card: where it stopped, and what has to be true before resuming. */
    public static String cardLine(Checkpoint.Saved saved, boolean screenOn) {
        StringBuilder sb = new StringBuilder("Stopped while the app was closed");
        if (saved.step > 0) sb.append(" at step ").append(saved.step);
        sb.append('.');
        if (saved.hasPending()) {
            sb.append(" One action was in flight, so it may or may not have happened: the run looks at the")
                    .append(" screen before it does anything.");
        }
        if (!screenOn) {
            sb.append(" Screen control is off after the app was closed: turn it back on before you resume.");
        }
        return sb.toString();
    }

    private static String oneLine(String s) {
        String t = s == null ? "" : s.trim().replace('\n', ' ');
        return t.length() > 120 ? t.substring(0, 120) + "\u2026" : t;
    }
}
