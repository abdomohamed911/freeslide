package com.freeslide;

import java.util.List;

/**
 * A number on a keypad, pressed as keys.
 *
 * Clock's timer screen is a keypad of digit buttons, not a text field, and the run spent seventy seconds with
 * "Timer for 0 seconds" on it because nothing it wrote into that field landed. Typing cannot work there: the
 * digits are controls. This finds the button for each digit in the element list, in order, so "700" becomes
 * three presses on real controls instead of a text command that goes nowhere.
 *
 * Plain Java, no Android: the matching is what is worth testing.
 */
public final class Keypad {

    private Keypad() {
    }

    /** The digits in the text, in order, or empty when there are none. */
    public static String digitsOf(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.toString();
    }

    /**
     * The element number of the key for one digit, or 0 when the screen has no such key.
     *
     * A key is a row whose own words are exactly that digit, and the first such row wins: a keypad lists its keys
     * once, and a row like "1m" is a preset, not the 1 key.
     */
    public static int keyFor(char digit, List<String> labels) {
        if (labels == null || labels.isEmpty()) return 0;
        String want = String.valueOf(digit);
        for (String line : labels) {
            if (line == null) continue;
            String text = Evidence.quoted(line);
            if (!want.equals(text)) continue;
            int id = numberAt(line);
            if (id > 0) return id;
        }
        return 0;
    }

    /** Every digit in order, as element numbers, or null when one of them has no key on this screen. */
    public static int[] keysFor(String digits, List<String> labels) {
        String d = digitsOf(digits);
        if (d.isEmpty()) return null;
        int[] out = new int[d.length()];
        for (int i = 0; i < d.length(); i++) {
            int id = keyFor(d.charAt(i), labels);
            if (id <= 0) return null;
            out[i] = id;
        }
        return out;
    }

    /** The element number a line starts with, as in "#12 [Button] "7"", or 0. */
    public static int numberAt(String line) {
        if (line == null || !line.startsWith("#")) return 0;
        int i = 1;
        int n = 0;
        boolean any = false;
        while (i < line.length() && Character.isDigit(line.charAt(i))) {
            n = n * 10 + (line.charAt(i) - '0');
            any = true;
            i++;
        }
        return any ? n : 0;
    }
}
