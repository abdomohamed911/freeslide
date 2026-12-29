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

    /**
     * The value of a digit in any of the three sets a phone in this part of the world writes with:
     * ASCII 0-9, Arabic-Indic U+0660-U+0669 and Persian U+06F0-U+06F9. -1 for anything else.
     *
     * The Arabic-Indic set is what an Arabic keyboard produces, so a card number copied from a page or
     * typed on the phone is often written with it. A filter that only knows ASCII sees nothing.
     */
    static int digit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= '\u0660' && c <= '\u0669') return c - '\u0660';
        if (c >= '\u06f0' && c <= '\u06f9') return c - '\u06f0';
        return -1;
    }

    /** The same reading, for the tests: the digit string this text is, in ASCII. */
    public static String digitsForTest(String text) {
        return digits(text);
    }

    /** True for any digit in any of the three sets. */
    static boolean isDigit(char c) {
        return digit(c) >= 0;
    }

    /** The digits in the text, in ASCII, with the spaces and dashes people write between them removed. */
    static String digits(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int d = digit(c);
            if (d >= 0) sb.append((char) ('0' + d));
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

    /**
     * The text with anything that looks like a card number, an identity number or a one-time code taken
     * out, for the things that leave the phone: the screen text sent to the model, a transcript, a page.
     *
     * This is a filter, not a guarantee. It finds numbers, so it cannot see a name, an address, a
     * photograph of a document, or a secret written in words. It is the app's own rule, and the report
     * says plainly what it cannot do.
     */
    public static String scrub(String text) {
        if (text == null || text.isEmpty()) return text;
        StringBuilder out = new StringBuilder(text.length());
        StringBuilder run = new StringBuilder();
        for (int i = 0; i <= text.length(); i++) {
            char c = i < text.length() ? text.charAt(i) : ' ';
            boolean numeric = isDigit(c) || ((c == ' ' || c == '-' || c == '.') && run.length() > 0);
            if (numeric && i < text.length()) {
                run.append(c);
                continue;
            }
            if (run.length() > 0) {
                String token = run.toString();
                String d = digits(token);
                Kind k = Kind.NONE;
                if (d.length() >= 13 && d.length() <= 19 && luhn(d)) k = Kind.CARD;
                else if (d.length() == 14 && (d.startsWith("2") || d.startsWith("3"))) k = Kind.ID;
                else if (d.length() >= 6 && d.length() <= 8 && token.trim().length() == d.length()
                        && (d.startsWith("0") || token.trim().length() <= 6)) k = Kind.CODE;
                // The separators at the end of the run belong to the sentence, not to the number.
                int tail = 0;
                for (int j = token.length() - 1; j >= 0; j--) {
                    char t = token.charAt(j);
                    if (t == ' ' || t == '-' || t == '.') tail++;
                    else break;
                }
                out.append(k == Kind.NONE ? token : "[" + k.name().toLowerCase() + " removed]"
                        + token.substring(token.length() - tail));
                run.setLength(0);
            }
            if (i < text.length()) out.append(c);
        }
        return out.toString();
    }

    /** True when the text holds anything the scrubber would remove. */
    public static boolean hasSensitive(String text) {
        return text != null && !text.equals(scrub(text));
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
