package com.freeslide;

/**
 * What a dropped live connection means.
 *
 * On the owner's phone the resume reported success, then three seconds later the new socket's reader threw a
 * SocketException and the whole call ended. The transport had failed, not the conversation: the handle was
 * still good, and the app had two resumes of its own left to use. Closing a session because a socket died is
 * the difference between "the call reconnected" and "the call ended", and only one of those is useful.
 *
 * So a transport failure is resumed, within the same bound the stall watchdog uses. Anything else - the server
 * saying the model does not do live sessions, a close with a reason - is a session that really ended, and it is
 * not reopened behind the owner's back.
 */
public final class Drop {

    private Drop() {
    }

    /** The bound on resumes in one call, shared with the stall watchdog. */
    public static final int MAX_RESUMES = 2;

    /** True when the failure is the connection rather than the session. */
    public static boolean transport(String why) {
        if (why == null) return false;
        String w = why.trim();
        if (w.isEmpty()) return false;
        return w.equals("SocketException") || w.equals("SocketTimeoutException") || w.equals("EOFException")
                || w.equals("SSLException") || w.equals("SSLHandshakeException") || w.equals("IOException")
                || w.equals("ClosedChannelException") || w.equals("Connection reset")
                || w.toLowerCase(java.util.Locale.ROOT).contains("connection reset")
                || w.toLowerCase(java.util.Locale.ROOT).contains("broken pipe");
    }

    /**
     * True when this drop should be answered with a resume rather than by ending the call.
     *
     * A resume already in flight owns the next attempt, and the bound is the same one the watchdog uses, so a
     * phone with no network cannot turn this into a loop.
     */
    public static boolean resume(String why, boolean active, boolean resuming, int resumesThisCall) {
        if (!active) return false;
        if (resuming) return false;
        if (resumesThisCall >= MAX_RESUMES) return false;
        return transport(why);
    }
}
