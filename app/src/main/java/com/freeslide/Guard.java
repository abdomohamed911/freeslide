package com.freeslide;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deny by default for the things that cost money, leave the phone, or weaken its security.
 * Nothing here decides by itself whether to ask: the caller does, and a headless caller
 * (the local API or the relay) refuses instead of asking, because nobody is looking at the screen.
 */
public final class Guard {

    public enum Verdict { OK, ASK, DENY }

    /**
     * DENY is terminal: the app refuses and nothing in this run overrides it. It is used for one class
     * only, moving money from the phone, because that is the one thing here that cannot be undone by
     * reading the screen again.
     */
    public static final class Decision {
        public final Verdict verdict;
        public final String category;
        public final String what;

        Decision(Verdict verdict, String category, String what) {
            this.verdict = verdict;
            this.category = category;
            this.what = what;
        }

        public String toString() {
            return verdict + "|" + category + "|" + what;
        }
    }

    private static final Decision OK = new Decision(Verdict.OK, "", "");

    private static Pattern words(String... list) {
        StringBuilder sb = new StringBuilder("(?i)\\b(");
        for (int i = 0; i < list.length; i++) {
            if (i > 0) sb.append('|');
            sb.append(Pattern.quote(list[i]));
        }
        return Pattern.compile(sb.append(")\\b").toString());
    }

    private static final Pattern DESTROY = words(
            "uninstall", "remove app", "clear data", "clear storage", "factory reset", "erase all data",
            "delete account", "deactivate account", "wipe", "format",
            // A button can say just this, and "Delete" on its own is how a list item is removed.
            "delete", "remove", "erase", "trash", "discard");

    private static final Pattern MONEY = words(
            "pay", "payment", "send money", "transfer", "checkout", "buy", "buy now", "place order",
            "place your order", "subscribe", "purchase", "top up", "recharge", "donate", "confirm order",
            "add to cart", "order now", "upgrade plan");

    private static final Pattern SENDING = words(
            "send", "post", "publish", "comment", "reply", "share", "tweet", "message", "call",
            "submit", "apply now", "book", "confirm booking", "reserve", "invite");

    private static final Pattern SECURITY = words(
            "developer options", "usb debugging", "install unknown apps", "special app access",
            "device admin", "accessibility", "screen lock", "fingerprint", "face unlock", "vpn",
            "private dns", "work profile", "device administrators", "encryption", "unknown sources");

    private static final String[] MONEY_PACKAGES = {
            "bank", "wallet", "paypal", "instapay", "fawry", "binance", "paymob", "stripe",
            "pay.google", "android.payments", "checkout", "valu", "amex", "mastercard", "visa"
    };

    /**
     * Arabic, written the way people actually write it. Diacritics are dropped, the hamza forms of
     * alef are unified, ta marbuta becomes ha and alef maqsura becomes ya, so "إِرْسَال" and "ارسال"
     * are the same word to the gate.
     */
    static String normaliseArabic(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x064B && c <= 0x0652) continue; // harakat
            if (c == 0x0670 || c == 0x0640 || c == 0x0653 || c == 0x0654 || c == 0x0655) continue;
            switch (c) {
                case '\u0623': case '\u0625': case '\u0622': case '\u0671': c = '\u0627'; break; // alef
                case '\u0629': c = '\u0647'; break; // ta marbuta -> ha
                case '\u0649': c = '\u064A'; break; // alef maqsura -> ya
                case '\u0624': c = '\u0648'; break; // waw with hamza
                case '\u0626': c = '\u064A'; break; // ya with hamza
                default: break;
            }
            sb.append(c);
        }
        return sb.toString().toLowerCase(Locale.US);
    }

    /**
     * Arabic words that cost money, leave the phone or weaken it. Matched as substrings on the
     * normalised label, because Java's word boundary is ASCII and never fires inside Arabic text.
     */
    private static final String[] AR_DESTROY = {
            "حذف", "احذف", "امسح", "مسح", "ازاله", "ازل", "الغاء الحساب", "حذف الحساب", "الغاء التثبيت",
            "ازاله التطبيق", "تصفير", "فرمته", "الغاء التنشيط"
    };
    private static final String[] AR_MONEY = {
            "ادفع", "دفع", "شراء", "اشتري", "تحويل", "سداد", "اشتراك", "تبرع", "اطلب", "السله",
            "تاكيد الطلب", "رصيد", "فواتير", "فلوس"
    };
    private static final String[] AR_SENDING = {
            "ارسال", "ارسل", "ابعث", "نشر", "تعليق", "رد", "مشاركه", "اتصال", "اتصل", "حجز", "احجز",
            "دعوه", "تاكيد الحجز", "ارسال رساله"
    };
    private static final String[] AR_SECURITY = {
            "خيارات المطور", "تصحيح usb", "اداره الجهاز", "قفل الشاشه", "بصمه", "شبكه خاصه",
            "صلاحيات خاصه", "اداره التطبيقات", "الصلاحيه", "امان"
    };

    private static boolean hasAny(String text, String[] phrases) {
        for (String phrase : phrases) {
            if (text.contains(phrase)) return true;
        }
        return false;
    }

    /** label is the element's text when the action presses an element; pkg is the app in front. */
    public static Decision check(String label, String pkg) {
        String l = label == null ? "" : label.toLowerCase(Locale.US);
        String ar = normaliseArabic(label);
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.US);
        if (l.isEmpty() && p.isEmpty()) return OK;

        if (DESTROY.matcher(l).find()) return ask("uninstall or erase", l);
        if (hasAny(ar, AR_DESTROY)) return ask("uninstall or erase", l);
        if (MONEY.matcher(l).find()) return block("money", l);
        if (hasAny(ar, AR_MONEY)) return block("money", l);
        for (String k : MONEY_PACKAGES) {
            // Inside a bank or a wallet every press is worth asking about, but only a control that
            // actually moves money is refused outright: browsing a bank app is not paying.
            if (p.contains(k)) return ask("money", pkg);
        }
        if (p.contains("settings") && SECURITY.matcher(l).find()) return ask("a security setting", l);
        if (p.contains("settings") && hasAny(ar, AR_SECURITY)) return ask("a security setting", l);
        if (SENDING.matcher(l).find()) return ask("sending something", l);
        if (hasAny(ar, AR_SENDING)) return ask("sending something", l);
        return OK;
    }

    /** A question the owner can answer in this run. */
    private static Decision ask(String category, String what) {
        return new Decision(Verdict.ASK, category, what);
    }

    /** The one thing the app refuses outright. No approval in this run turns it into a question. */
    private static Decision block(String category, String what) {
        return new Decision(Verdict.DENY, category, what);
    }
}
