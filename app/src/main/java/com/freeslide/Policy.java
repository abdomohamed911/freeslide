package com.freeslide;

import java.util.Locale;

/**
 * What must be asked about, whatever the model decides.
 *
 * The app's safety gate reads the words on the control it is about to press, and that works when a
 * button says "Send" or "Pay". It does not work when the button says "OK" inside a chat app, or when a
 * message is sent by pressing enter in a field. The model is asked to confirm such things, but a model
 * is guidance: the report from My Dive says exactly this, that approval must not depend on the model.
 *
 * So this is the app's own rule, and it does not consult the model: in a messaging app, sending is a
 * send; in a payment or banking app, a press is a payment; anything that installs, removes, or changes
 * a permission is asked about wherever it happens.
 */
public final class Policy {

    public enum Act { SEND, PAY, DELETE, INSTALL, PERMISSION, OTHER }

    /** Packages where a press or an enter sends something to another person. */
    private static final String[] MESSAGING = {
            "whatsapp", "telegram", "messenger", "instagram", "com.android.mms", "messaging",
            "com.google.android.apps.messaging", "signal", "viber", "imo", "snapchat", "twitter", "x.android"
    };

    /** Packages where a press can move money. */
    private static final String[] MONEY = {
            "bank", "wallet", "paypal", "instapay", "fawry", "vodafone", "etisalat", "orange", "we",
            "stripe", "pay.google", "com.android.vending"
    };

    private Policy() {
    }

    /** The words that make a control a delete, in English and in Egyptian Arabic. */
    private static boolean deletes(String label) {
        if (label == null) return false;
        String l = label.toLowerCase(Locale.ROOT);
        return l.contains("delete") || l.contains("remove") || l.contains("erase") || l.contains("trash")
                || l.contains("uninstall") || l.contains("مسح") || l.contains("امسح")
                || l.contains("حذف") || l.contains("احذف") || l.contains("شيل") || l.contains("الغاء الحساب");
    }

    private static boolean installs(String pkg, String label) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        String l = label == null ? "" : label.toLowerCase(Locale.ROOT);
        return p.contains("packageinstaller") || p.contains("permissioncontroller")
                || l.contains("install") || l.contains("تثبيت") || l.contains("صلاحية")
                || l.contains("صلاحيات") || l.contains("permission");
    }

    private static boolean in(String pkg, String[] list) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String s : list) if (p.contains(s)) return true;
        return false;
    }

    /**
     * What this action is, judged by where it happens and what it touches. A press or an enter inside a
     * messaging app is a send even when the control says nothing useful.
     */
    public static Act of(String cmd, String pkg, String label) {
        if (cmd == null) return Act.OTHER;
        String c = cmd.toLowerCase(Locale.ROOT);
        boolean acts = c.equals("press") || c.equals("long") || c.equals("tap") || c.equals("enter")
                || c.equals("type");
        if (!acts) return Act.OTHER;
        if (deletes(label)) return Act.DELETE;
        if (installs(pkg, label)) return Act.INSTALL;
        if (in(pkg, MONEY)) return Act.PAY;
        if (in(pkg, MESSAGING) && (c.equals("press") || c.equals("enter") || c.equals("tap") || c.equals("long"))) {
            return Act.SEND;
        }
        String l = label == null ? "" : label.toLowerCase(Locale.ROOT);
        if (l.contains("send") || l.contains("ارسال") || l.contains("ابعت") || l.contains("pay")
                || l.contains("ادفع") || l.contains("transfer") || l.contains("تحويل")) {
            return l.contains("pay") || l.contains("ادفع") || l.contains("transfer") || l.contains("تحويل")
                    ? Act.PAY : Act.SEND;
        }
        return Act.OTHER;
    }

    /** True when the owner has to say yes to this one, whatever the model says. */
    public static boolean mustAsk(Act a) {
        return a == Act.SEND || a == Act.PAY || a == Act.DELETE || a == Act.INSTALL || a == Act.PERMISSION;
    }

    /** The words the card shows. */
    public static String why(Act a, String label) {
        String what = label == null || label.trim().isEmpty() ? "this control" : "\"" + label.trim() + "\"";
        switch (a) {
            case SEND:
                return "pressing " + what + " sends something to someone else";
            case PAY:
                return "pressing " + what + " can move money";
            case DELETE:
                return "pressing " + what + " deletes something for good";
            case INSTALL:
                return "pressing " + what + " installs or changes permissions";
            case PERMISSION:
                return "pressing " + what + " changes a permission";
            default:
                return "pressing " + what;
        }
    }

    /** The name the approval memory uses, so one yes covers this kind of action for the session. */
    public static String category(Act a) {
        // The same names the safety gate uses, so one yes covers the action whichever of the two rules
        // asked for it. Two names for the same thing meant the owner was asked twice in a row.
        switch (a) {
            case SEND: return "sending something";
            case PAY: return "money";
            case DELETE: return "uninstall or erase";
            case INSTALL: return "installing or permissions";
            case PERMISSION: return "a security setting";
            default: return "other";
        }
    }
}
