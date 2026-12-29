package com.freeslide;

import java.util.Locale;

/**
 * Consent buttons, matched as buttons and not as words inside a sentence.
 *
 * The bug this exists for: the setup-screen check looked for "ok" with a substring match, so the chat
 * bubble "It looks like you are asking for permission" contained "ok" (in "looks") and was pressed as if
 * it were the OK button. Every command after that became a tap on that bubble.
 *
 * So a label is a button here only when the whole label is the word, give or take punctuation and case,
 * and never when it is a sentence. Consent is decided by its own list, because pressing Allow is not
 * navigation: it grants something.
 */
public final class Consent {

    private Consent() {
    }

    private static String clean(String label) {
        String l = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        while (l.endsWith(".") || l.endsWith("!") || l.endsWith(" ") || l.endsWith(":")) {
            l = l.substring(0, l.length() - 1);
        }
        return l;
    }

    /**
     * True when this label is the OK button itself: "OK", "Okay", "OK.", "حسنا".
     *
     * A sentence is never an OK button, however many times it says ok inside a word.
     */
    public static boolean ok(String label) {
        String l = clean(label);
        if (l.isEmpty() || l.length() > 12) return false;
        if (l.split("\\s+").length > 2) return false;
        switch (l) {
            case "ok":
            case "okay":
            case "okey":
            case "k":
            case "حسنا":
            case "حسنًا":
            case "موافق":
            case "تمام":
                return true;
            default:
                return false;
        }
    }

    /** The words a consent or permission button uses, in English and Egyptian Arabic. */
    private static final String[] ASK = {
            "allow", "allow all", "while using the app", "only this time", "agree", "i agree", "accept",
            "accept all", "turn on", "grant", "permit", "enable", "activate", "authorise", "authorize",
            "sign in", "continue", "got it", "السماح", "سماح", "موافق", "اوافق", "اقبل", "تفعيل",
            "تشغيل", "منح", "متابعة", "حسنا"
    };

    /**
     * True when pressing this control grants something: a permission, consent to terms, or a switch that
     * lets an app do more. These are asked about every single time, never pressed automatically.
     */
    /** Words that decline or dismiss. They grant nothing, so they are never a consent question. */
    private static final String[] DECLINE = {
            "don't allow", "dont allow", "deny", "not now", "no thanks", "no thank you", "cancel", "skip",
            "close", "dismiss", "later", "رفض", "ليس الان", "لا شكرا", "الغاء", "تخطي", "لاحقا"
    };

    public static boolean needsApproval(String label) {
        String l = clean(label);
        if (l.isEmpty()) return false;
        for (String d : DECLINE) {
            if (l.equals(d) || l.startsWith(d + " ") || l.endsWith(" " + d)) return false;
            String a = Guard.normaliseArabic(d);
            if (!a.isEmpty() && Guard.normaliseArabic(label).contains(a)) return false;
        }
        // A sentence is not a button, whatever it contains.
        if (l.split("\\s+").length > 4) return false;
        String ar = Guard.normaliseArabic(label);
        for (String w : ASK) {
            if (l.equals(w) || l.startsWith(w + " ") || l.endsWith(" " + w) || l.contains(" " + w + " ")) {
                return true;
            }
            String a = Guard.normaliseArabic(w);
            if (!a.isEmpty() && ar.contains(a)) return true;
        }
        return false;
    }
}
