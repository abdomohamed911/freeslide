package com.freeslide;

/**
 * What the app will not type, decided here and not by the model.
 *
 * The instructions to the model already said not to type card numbers, identity numbers and one-time
 * codes. That is guidance, and guidance is not a boundary: a model reply, or a page that says "enter
 * your card number to continue", can ask for it and be obeyed. This is the app's own check, made
 * before any text reaches a field, and it does not care what asked.
 */
public final class Sensitive {

    public enum Kind { NONE, CARD, ID, CODE }

    private Sensitive() {
    }

    /** The digits in the text, with the spaces and dashes people write between them removed. */
    static String digits(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
            else if (c == ' ' || c == '-' || c == '.' || c == '\u00a0') continue;
            else return "";
        }
        return sb.toString();
    }

    /** The Luhn check every card number passes and almost no other number does. */
    static boolean luhn(String d) {
        if (d == null || d.length() < 12) return false;
        int sum = 0;
        boolean dbl = false;
        for (int i = d.length() - 1; i >= 0; i--) {
            int v = d.charAt(i) - '0';
            if (dbl) {
                v *= 2;
                if (v > 9) v -= 9;
            }
            sum += v;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }

    private static boolean labelHas(String label, String... words) {
        if (label == null) return false;
        String l = label.toLowerCase();
        for (String w : words) if (l.contains(w)) return true;
        return false;
    }

    /**
     * What this text is, given the field it would go into. The field's label matters: four digits in a
     * field marked "verification code" is a code, and four digits in a quantity field is a number.
     */
    public static Kind classify(String text, String fieldLabel) {
        String d = digits(text);
        if (d.isEmpty()) return Kind.NONE;
        if (d.length() >= 13 && d.length() <= 19 && luhn(d)) return Kind.CARD;
        if (labelHas(fieldLabel, "code", "otp", "one-time", "one time", "verification", "2fa", "authenticator")
                && d.length() >= 4 && d.length() <= 10) return Kind.CODE;
        if (labelHas(fieldLabel, "id", "national", "passport", "ssn", "social security", "iqama", "licence", "license")
                && d.length() >= 6 && d.length() <= 20) return Kind.ID;
        // A national identity number in a field that says nothing: the Egyptian one is fourteen digits.
        if (d.length() == 14 && (d.startsWith("2") || d.startsWith("3"))) return Kind.ID;
        return Kind.NONE;
    }

    /** The sentence the owner sees, and the log keeps. */
    public static String why(Kind k) {
        switch (k) {
            case CARD:
                return "that looks like a card number, so it was not typed";
            case ID:
                return "that looks like an identity number, so it was not typed";
            case CODE:
                return "that looks like a one-time code, so it was not typed";
            default:
                return "";
        }
    }
}
