package com.freeslide;

import java.util.List;

/**
 * Which app is really in front, decided from the windows rather than from the last event.
 *
 * The last event is not the last app: our own overlay, a notification shade, a keyboard or a system
 * dialog all report a package, and taking the most recent one made the app think its own overlay was the
 * app in front. That is how a run reported "FreeSlide's own screen" while the screen was Chrome, refused
 * to act, and stopped.
 *
 * So the answer comes from the windows Android reports: an application window, active or focused, whose
 * root belongs to an app that is not ours. When there is no such window the answer is "unknown" rather
 * than a guess, and the caller observes again instead of acting.
 *
 * Plain Java, so the picking is tested without a phone. Screen turns the real windows into these.
 */
public final class Windows {

    public static final int TYPE_APPLICATION = 1;
    public static final int TYPE_INPUT_METHOD = 2;
    public static final int TYPE_SYSTEM = 3;
    public static final int TYPE_ACCESSIBILITY_OVERLAY = 4;

    /** One window, as much of it as the decision needs. */
    public static final class Win {
        public final int type;
        public final boolean active;
        public final boolean focused;
        public final String pkg;

        public Win(int type, boolean active, boolean focused, String pkg) {
            this.type = type;
            this.active = active;
            this.focused = focused;
            this.pkg = pkg == null ? "" : pkg.trim();
        }
    }

    /** What the app in front is: another app, this app, or something that cannot be told. */
    public enum Kind { OTHER, OWN, UNKNOWN }

    /** The answer, with the package when there is one. */
    public static final class Where {
        public final Kind kind;
        public final String pkg;

        public Where(Kind kind, String pkg) {
            this.kind = kind;
            this.pkg = pkg == null ? "" : pkg.trim();
        }

        @Override
        public String toString() {
            return kind + (pkg.isEmpty() ? "" : ":" + pkg);
        }
    }

    private Windows() {
    }

    /**
     * The same decision as pick(), but it says which of the three it is.
     *
     * This is the state the gate needs: "another app" can be acted on, "this app" and "cannot tell" can
     * only be left, and confusing the last two with "another app" is what made a run press nothing.
     */
    public static Where where(List<Win> windows, String ownPkg) {
        boolean sawOwn = false;
        if (windows != null) {
            for (Win w : windows) {
                if (w == null) continue;
                if (w.type != TYPE_APPLICATION) continue;
                if (!w.active && !w.focused) continue;
                if (w.pkg.isEmpty()) continue;
                if (Front.own(w.pkg, ownPkg)) {
                    sawOwn = true;
                    continue;
                }
                return new Where(Kind.OTHER, w.pkg);
            }
        }
        return new Where(sawOwn ? Kind.OWN : Kind.UNKNOWN, "");
    }

    /**
     * The package of the app in front, or an empty string when that cannot be told.
     *
     * @param windows the windows Android reports, in its own order
     * @param ownPkg  this app's package, which is never the app in front
     * @param lastPkg the last app seen, used only when no window answers
     */
    /**
     * True when this app's own window is the one in front.
     *
     * {@link #pick} leaves our own windows out, so on a screen that is ours it answers "unknown". That is
     * right for naming the front app and wrong for a screenshot: a capture taken then shows this app to
     * itself, and the run spends its steps trying to open the app it is already in.
     */
    public static boolean ownInFront(List<Win> windows, String ownPkg) {
        if (windows == null) return false;
        for (Win w : windows) {
            if (w == null) continue;
            if (w.type != TYPE_APPLICATION) continue;
            if (!w.active && !w.focused) continue;
            if (Front.own(w.pkg, ownPkg)) return true;
        }
        return false;
    }

    public static String pick(List<Win> windows, String ownPkg, String lastPkg) {
        if (windows != null) {
            for (Win w : windows) {
                if (w == null) continue;
                if (w.type != TYPE_APPLICATION) continue;
                if (!w.active && !w.focused) continue;
                if (w.pkg.isEmpty()) continue;
                if (Front.own(w.pkg, ownPkg)) continue;
                return w.pkg;
            }
        }
        // His clarification, which replaces the last-app fallback in the sketch: when no window answers,
        // the answer is unknown. Acting on the last app seen is acting on a guess.
        return "";
    }
}
