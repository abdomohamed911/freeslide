package com.freeslide;

import java.util.Locale;

/**
 * An app as a person says it, never as Android names it.
 *
 * A device round had the owner reading "open com.google.android.deskclock" and "DONE ·
 * com.google.android.apps.nexuslauncher". A package name is not a name: it is an identifier, and it was
 * leaking into the chat, the interrupted bubble and the done card.
 */
public final class AppNames {

    private AppNames() {
    }

    /** A human name from a package, for places that have no Context: the chat, the journal, a note. */
    public static String human(String pkg) {
        String p = pkg == null ? "" : pkg.trim();
        if (p.isEmpty()) return "";
        String last = p.substring(p.lastIndexOf('.') + 1);
        String known = known(last);
        if (!known.isEmpty()) return known;
        String words = last.replace('_', ' ').trim();
        if (words.isEmpty()) return p;
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** The packages a phone actually shows in a day, named the way the launcher names them. */
    private static String known(String last) {
        switch (last.toLowerCase(Locale.ROOT)) {
            case "deskclock": case "clock":
                return "Clock";
            case "nexuslauncher": case "launcher": case "launcher3":
                return "Home screen";
            case "settings":
                return "Settings";
            case "chrome":
                return "Chrome";
            case "systemui":
                return "the phone's own screen";
            case "permissioncontroller": case "packageinstaller":
                return "an Android question";
            case "messages": case "mms":
                return "Messages";
            case "gm": case "gmail":
                return "Gmail";
            case "youtube":
                return "YouTube";
            case "vending": case "phonesky":
                return "Play Store";
            case "camera2": case "camera":
                return "Camera";
            default:
                return "";
        }
    }

    /** The same sentence with every package name in it said as an app. */
    public static String sentence(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (String word : text.split(" ", -1)) {
            if (word.startsWith("com.") || word.startsWith("org.") || word.startsWith("net.")) {
                out.append(human(word));
            } else {
                out.append(word);
            }
            out.append(' ');
        }
        return out.toString().trim();
    }
}
