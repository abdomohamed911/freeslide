package com.freeslide;

import java.util.List;
import java.util.Locale;

/**
 * Recognising the screen that is not the task: a permission prompt, an install prompt, a system dialog.
 *
 * The model can see these in the element list, but it has to notice them first, and a prompt that
 * interrupts a task reads like part of the task. This names it, once, in the prompt, so the next step is
 * a decision about the dialog rather than a press on whatever is behind it.
 *
 * It never decides what to press: a permission grant is an ask, and the safety groups already refuse or
 * ask about it.
 */
public final class Dialogs {

    private Dialogs() {
    }

    private static boolean has(List<String> labels, String... words) {
        if (labels == null) return false;
        for (String line : labels) {
            if (line == null) continue;
            String l = line.toLowerCase(Locale.ROOT);
            String ar = Guard.normaliseArabic(line);
            for (String w : words) {
                if (l.contains(w.toLowerCase(Locale.ROOT)) || ar.contains(Guard.normaliseArabic(w))) return true;
            }
        }
        return false;
    }

    /**
     * One line when something is in front that is not the task, or an empty string when nothing is.
     *
     * @param pkg    the package in front
     * @param labels the numbered element lines of the current reading
     */
    public static String note(String pkg, List<String> labels) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        if (p.contains("permissioncontroller") || p.contains("packageinstaller")) {
            return "a system permission or install prompt is in front. Decide it on purpose: allowing a "
                    + "permission is asked about first, and nothing here needs to be installed unless the "
                    + "task is to install it";
        }
        boolean allow = has(labels, "allow", "while using the app", "only this time", "سماح", "السماح");
        boolean deny = has(labels, "deny", "don't allow", "dont allow", "not now", "رفض", "ليس الان");
        if (allow && deny) {
            return "a permission dialog is in front (there is an allow and a deny). Say which one the task "
                    + "needs before pressing anything, and expect a question from the app if it is the allow";
        }
        boolean ok = has(labels, "ok", "okay", "got it", "حسنا", "موافق");
        boolean cancel = has(labels, "cancel", "no thanks", "الغاء", "لا شكرا");
        if (ok && cancel && (p.contains("systemui") || p.contains("android") || p.contains("settings"))) {
            return "a system dialog is in front. Answer it, or dismiss it, before going back to the task";
        }
        if (p.contains("systemui") && has(labels, "update", "restart", "تحديث")) {
            return "a system update prompt is in front. It is not part of the task: dismiss it";
        }
        return "";
    }
}
