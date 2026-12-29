package com.freeslide;

/**
 * The end of a log that has grown too big.
 *
 * The app's log file used to be cut back to the last four hundred lines held in memory. During a
 * spell where the accessibility service is being restarted, those four hundred lines are all
 * "screen control off", and the lines that explain what actually happened are exactly the ones
 * dropped. That is what made a run impossible to read after the fact.
 *
 * This keeps the tail of the file itself, cut at a line boundary, and says on the first line that
 * older lines were dropped.
 */
public final class Tail {

    public static final String CUT = "--- older lines dropped ---";

    private Tail() {
    }

    /** The last max bytes of all, starting at a whole line, with a marker when anything was cut. */
    public static byte[] keep(byte[] all, int max) {
        if (all == null || all.length == 0) return new byte[0];
        if (max <= 0) return new byte[0];
        if (all.length <= max) return all;

        int start = all.length - max;
        // A line that begins before the cut is half a line now: skip to the next one.
        int nl = -1;
        for (int i = start; i < all.length; i++) {
            if (all[i] == '\n') {
                nl = i;
                break;
            }
        }
        if (nl < 0) {
            // One enormous line and no break at all: keep the end of it rather than nothing.
            nl = start - 1;
        }
        int from = nl + 1;
        if (from >= all.length) from = all.length;

        byte[] marker = (CUT + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] out = new byte[marker.length + (all.length - from)];
        System.arraycopy(marker, 0, out, 0, marker.length);
        System.arraycopy(all, from, out, marker.length, all.length - from);
        return out;
    }
}
