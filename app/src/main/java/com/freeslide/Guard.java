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
            "delete account", "deactivate account", "wipe", "format");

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

    /** label is the element's text when the action presses an element; pkg is the app in front. */
    public static Decision check(String label, String pkg) {
        String l = label == null ? "" : label.toLowerCase(Locale.US);
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.US);
        if (l.isEmpty() && p.isEmpty()) return OK;

        if (DESTROY.matcher(l).find()) return deny("uninstall or erase", l);
        if (MONEY.matcher(l).find()) return deny("money", l);
        for (String k : MONEY_PACKAGES) {
            if (p.contains(k)) return deny("money", pkg);
        }
        if (p.contains("settings") && SECURITY.matcher(l).find()) return deny("a security setting", l);
        if (SENDING.matcher(l).find()) return deny("sending something", l);
        return OK;
    }

    private static Decision deny(String category, String what) {
        return new Decision(Verdict.ASK, category, what);
    }
}
