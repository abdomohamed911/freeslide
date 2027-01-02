package com.freeslide;

import java.util.List;
import java.util.Locale;

/**
 * A permission dialog is a decision only the owner can make, and a run must treat it as one.
 *
 * On the owner's phone a screen-capture consent prompt sat over the launcher while the run looked busy and did
 * nothing, and the app never said what it was waiting for. The rule is not "press Allow for him": it is to name the
 * permission in plain words, stop touching the screen, wait for his decision, and carry on or stop according to what he
 * chose. A dialog is never progress, and waiting for a grant that is not coming is not waiting, it is a loop.
 *
 * Plain Java, so the recognition is tested without a phone.
 */
public final class Permission {

    private Permission() {
    }

    private static boolean has(List<String> labels, String... words) {
        if (labels == null) return false;
        for (String line : labels) {
            if (line == null) continue;
            String l = line.toLowerCase(Locale.ROOT);
            for (String w : words) {
                if (l.contains(w.toLowerCase(Locale.ROOT))) return true;
            }
        }
        return false;
    }

    /**
     * The permission a dialog in front is asking for, in plain words, or "" when this is not a permission dialog.
     *
     * @param pkg    the package in front
     * @param labels the numbered element lines of the current reading
     */
    public static String name(String pkg, List<String> labels) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        // Only a system window can be asking for the screen. This ran over the labels of whatever was in front, and
        // the owner's phone stopped twice with "Please dismiss the screen sharing dialog" while Files was the only
        // window and no dialog existed: a word in a file list was enough. A normal app's own labels are never a
        // capture request.
        boolean systemWindow = p.isEmpty() || p.equals("android") || p.contains("systemui")
                || p.contains("permissioncontroller") || p.contains("packageinstaller")
                || p.contains("permission") || p.contains("settings");
        boolean consent = systemWindow && has(labels, "allow once", "start recording", "start capturing",
                "screen capture", "cast", "record or cast");
        if (consent) return "sharing your screen";
        if (has(labels, "allow all the time", "while using the app", "only this time")
                && has(labels, "deny", "don't allow", "dont allow")) {
            if (has(labels, "camera", "microphone", "photos", "files", "location", "contacts", "notifications")) {
                return "a phone permission the app behind it is asking for";
            }
            return "a phone permission";
        }
        if (p.contains("permissioncontroller") || p.contains("packageinstaller")) {
            return "a phone permission";
        }
        return "";
    }

    /**
     * The permission a window is asking for, from the window's owner and its own words.
     *
     * This is the classification the platform supports: the owner of the window says which kind of prompt it is, and
     * the title and buttons are read off the dialog itself, so it works on an Arabic screen as well as an English one.
     */
    public static String fromWindow(String pkg, String title, String buttons) {
        return fromWindow(pkg, "", title, buttons);
    }

    /**
     * The same, with the window's class name.
     *
     * The class name is the one part of a dialog the accessibility event always carries: a dialog from an app that
     * is not ours has no source to read, and the window walk answers nothing while it owns the screen, so the class
     * (android.app.AlertDialog and its relatives) is what tells a dialog from an app that has just opened.
     */
    public static String fromWindow(String pkg, String cls, String title, String buttons) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        String c = cls == null ? "" : cls.toLowerCase(Locale.ROOT);
        String all = ((title == null ? "" : title) + " " + (buttons == null ? "" : buttons))
                .toLowerCase(Locale.ROOT);
        // Nothing at all is not a dialog. An empty record was read as "something Android needs you to decide", which
        // is the sentence that parked a run for three minutes with no prompt on the screen.
        if (p.isEmpty() && c.isEmpty() && all.trim().isEmpty()) return "";
        if (c.contains("dialog") && !all.trim().isEmpty()) {
            return "something Android needs you to decide";
        }
        // Only when the window is a dialog and its own words are about capturing: the word "screen" alone appears on
        // the status bar, in notifications and in ordinary app text, and matching it made a run stop for a dialog that
        // was not on the screen at all.
        boolean captureWords = all.contains("allow once") || all.contains("start now")
                || all.contains("record or cast") || all.contains("start recording")
                || all.contains("start capturing");
        if (c.contains("dialog") && captureWords) return "sharing your screen";
        if (p.contains("systemui") && captureWords) return "sharing your screen";
        if (p.contains("permissioncontroller") || p.contains("packageinstaller")) {
            return "a phone permission the app behind it is asking for";
        }
        // A system window on its own is not a question. The status bar, the navigation bar and notifications all come
        // from the same package, and calling every one of them a decision is how a run stopped for a dialog that was
        // never on the phone. A decision has a dialog class, or it has buttons to press.
        if (p.equals("android") && (c.contains("dialog") || all.contains("allow") || all.contains("deny"))) {
            return "something Android needs you to decide";
        }
        if (p.contains("systemui") && (c.contains("dialog") || all.contains("allow") || all.contains("deny"))) {
            return "something Android needs you to decide";
        }
        return "";
    }

    /** What the owner is told: what is being asked, that it is his decision, and what happens either way. */
    public static String say(String permission) {
        String what = permission == null || permission.isEmpty() ? "a permission" : permission;
        return "Android is asking about " + what + ". That is your decision, so I am not touching the screen: "
                + "press Allow or Deny on the phone. If you allow it I carry on, and if you deny it I will tell you "
                + "what I could not do.";
    }

    /** What the model is told while a permission dialog is in front: nothing on the screen is its to press. */
    public static String refused(String permission) {
        String what = permission == null || permission.isEmpty() ? "a permission" : permission;
        return "hard:a dialog about " + what + " is in front and it is the owner's decision, so nothing is pressed "
                + "until it is answered. Do not press Allow or Deny";
    }

    /**
     * The line a run ends with when the dialog outlasts the wait.
     *
     * A dialog no longer stops a run by being seen a few times: the run parks and looks once a second, and only the
     * ceiling in {@link Park} ends it. This is the sentence for that case, and it says the time that was spent.
     */
    public static String gaveUp(String permission) {
        String what = permission == null || permission.isEmpty() ? "a permission" : permission;
        return "the dialog about " + what + " was still there after " + Park.ceilingMinutes()
                + " minutes, so I stopped instead of waiting for an answer that is not coming";
    }
}
