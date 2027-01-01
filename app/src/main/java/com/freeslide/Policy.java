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
    /**
     * Apps where a press can move money. Matched against the parts of the package name, never the whole
     * string, so a browser called webview is not the carrier WE and nothing called "value" is valU.
     */
    private static final String[] MONEY = {
            "bank", "wallet", "paypal", "instapay", "fawry", "paymob", "binance", "stripe", "vending",
            "vodafonecash", "etisalatcash", "valuapp"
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

    /**
     * True when one dot-separated part of the package starts with one of these names.
     *
     * Substring matching over the whole package name is how the WebView Browser Tester
     * (com.android.webview.browsertester) was read as the Egyptian carrier WE, which put a money card in
     * front of the owner for a Go arrow. A package is a list of parts; compare parts.
     */
    private static boolean in(String pkg, String[] list) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String part : p.split("\\.")) {
            if (part.isEmpty()) continue;
            for (String s : list) if (part.startsWith(s)) return true;
        }
        return false;
    }

    /** The words a generic confirm button says: inside a payment app, one of these is a payment. */
    private static boolean genericConfirm(String label) {
        if (label == null) return false;
        String l = label.trim().toLowerCase(Locale.ROOT);
        if (l.isEmpty()) return true;
        return l.equals("ok") || l.equals("okay") || l.equals("confirm") || l.equals("done")
                || l.equals("yes") || l.equals("continue") || l.equals("متابعة") || l.equals("تأكيد")
                || l.equals("تاكيد") || l.equals("موافق") || l.equals("حسنا");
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
        // Money is decided by the control first. A package name alone is only enough when the control
        // itself says nothing useful: a Go arrow or a Load URL button in a bank app is not a payment.
        if (in(pkg, MONEY) && genericConfirm(label)) return Act.PAY;
        String l = label == null ? "" : label.toLowerCase(Locale.ROOT);
        // In a messaging app a press is a send, except when the control is the app's own way forward: a first-run
        // "Continue as Duzz" was classified as sending to someone else, so the run refused the Messages welcome
        // screen and could never reach a conversation. A control that only moves through the app is navigation.
        if (in(pkg, MESSAGING) && !navigation(l)
                && (c.equals("press") || c.equals("enter") || c.equals("tap") || c.equals("long"))) {
            return Act.SEND;
        }
        if (l.contains("send") || l.contains("ارسال") || l.contains("ابعت") || l.contains("pay")
                || l.contains("ادفع") || l.contains("transfer") || l.contains("تحويل")) {
            return l.contains("pay") || l.contains("ادفع") || l.contains("transfer") || l.contains("تحويل")
                    ? Act.PAY : Act.SEND;
        }
        return Act.OTHER;
    }

    /**
     * A control that moves through an app's own screens rather than doing something to someone.
     *
     * Only when it carries no word that does something: "Continue" is navigation, "Send and continue" is not.
     */
    static boolean navigation(String l) {
        if (l == null) return false;
        // The label the app passes is the rendered element line: '#28 [Button] "Continue as Duzz" @500,187 click'.
        // Matching the whole line never matched, which is why a first-run button was still classified as a send after
        // the words were added. The quoted words are the control's own, so they are what is matched.
        String s = l.trim().toLowerCase(Locale.ROOT);
        int q1 = s.indexOf('"');
        int q2 = q1 < 0 ? -1 : s.indexOf('"', q1 + 1);
        if (q1 >= 0 && q2 > q1) s = s.substring(q1 + 1, q2).trim();
        if (s.isEmpty()) return false;
        for (String bad : new String[]{"send", "pay", "delete", "buy", "order", "share", "call", "ارسال", "ابعت",
                "ادفع", "حذف"}) {
            if (s.contains(bad)) return false;
        }
        // Only the words a first-run screen uses to move on. "OK" is not one of them: in a chat app a press on OK is
        // a guess about someone else's message, and that rule has to stand.
        return s.equals("continue") || s.startsWith("continue as") || s.startsWith("continue with")
                || s.equals("get started") || s.equals("not now") || s.equals("got it")
                || s.equals("no thanks") || s.contains("continue as ") || s.startsWith("continue,")
                // Opening a conversation is navigation inside the app: no message leaves until Send is pressed.
                || s.equals("start chat") || s.equals("new chat") || s.equals("new conversation")
                || s.equals("new message") || s.equals("compose") || s.equals("start conversation")
                // A search control in a messaging app searches; it does not send. The card was raised on
                // "#13 [Button] desc=\"Search messag...\"" and the run never reached the Send press.
                || s.startsWith("search") || s.contains("search")
                || s.startsWith("start chat") || s.startsWith("new message") || s.startsWith("new conversation");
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
