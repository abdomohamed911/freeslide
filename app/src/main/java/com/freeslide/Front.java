package com.freeslide;

/**
 * What "opened" means, and which screen is our own.
 *
 * An app is open when its package is the one in front, not when the intent was accepted: a start that
 * lands on the home screen, on a chooser or back in this app is a failed open, and calling it a success is
 * how a run walks away from a task it never started.
 *
 * This app's own screen is never a target. Its chat text is data he wrote or read, not something to press,
 * and a run that starts pressing its own messages is talking to itself.
 */
public final class Front {

    private Front() {
    }

    /** True when the package asked for is the one in front, or a process inside it. */
    public static boolean there(String requested, String front) {
        String r = requested == null ? "" : requested.trim().toLowerCase(java.util.Locale.ROOT);
        String f = front == null ? "" : front.trim().toLowerCase(java.util.Locale.ROOT);
        if (r.isEmpty() || f.isEmpty()) return false;
        return f.equals(r) || f.startsWith(r + ".");
    }

    /** True when the package in front is this app. */
    /**
     * True when the run should be sent back to the app it was working in.
     *
     * Our own screen in front between steps means the next observation is of ourselves. The run goes back to
     * the app it was in, a limited number of times, so a phone that insists on showing the app cannot loop.
     */
    public static boolean sendBack(String front, String ownPkg, String lastOther, int attempts) {
        if (lastOther == null || lastOther.trim().isEmpty()) return false;
        if (attempts >= 3) return false;
        return own(front, ownPkg);
    }

    public static boolean own(String pkg, String ownPkg) {
        String p = pkg == null ? "" : pkg.trim().toLowerCase(java.util.Locale.ROOT);
        String o = ownPkg == null ? "" : ownPkg.trim().toLowerCase(java.util.Locale.ROOT);
        if (o.isEmpty()) return false;
        return p.equals(o) || p.startsWith(o + ".");
    }
}
