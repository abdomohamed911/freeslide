package com.freeslide;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * The order a person reads the screen in.
 *
 * The model is given numbered elements and is told to press a number. If the numbers run in a different
 * order from the one the screen is read in, the model picks the element next to the one it meant, and
 * every step after that is wrong. Two things decide the order: rows run top to bottom, and inside a row
 * the direction follows the text, right to left for Arabic and left to right for English.
 */
public final class Order {

    /** One element as it sits on the screen, with the words it carries. */
    public static final class Box {
        public final int left, top, right, bottom;
        public final String text;

        public Box(int left, int top, int right, int bottom, String text) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.text = text == null ? "" : text;
        }

        int midY() {
            return (top + bottom) / 2;
        }

        int midX() {
            return (left + right) / 2;
        }
    }

    private Order() {
    }

    /** True when the text is mostly Arabic, which is written right to left. */
    public static boolean rightToLeft(String text) {
        if (text == null) return false;
        int arabic = 0, latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) arabic++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) latin++;
        }
        return arabic > latin;
    }

    /**
     * The elements in reading order. Two elements are on the same row when their middles are within
     * half the smaller height of each other, which is what a row of buttons looks like.
     */
    public static List<Box> reading(List<Box> boxes) {
        List<Box> out = new ArrayList<>();
        if (boxes == null || boxes.isEmpty()) return out;
        out.addAll(boxes);
        Collections.sort(out, Comparator.comparingInt(Box::midY).thenComparingInt(b -> b.left));
        // Group the rows, then order each row by its own direction.
        int i = 0;
        while (i < out.size()) {
            int j = i + 1;
            int tolerance = Math.max(4, (out.get(i).bottom - out.get(i).top) / 2);
            while (j < out.size() && Math.abs(out.get(j).midY() - out.get(i).midY()) <= tolerance) j++;
            if (j - i > 1) {
                List<Box> row = new ArrayList<>(out.subList(i, j));
                boolean rtl = false;
                for (Box b : row) if (rightToLeft(b.text)) rtl = true;
                final boolean right = rtl;
                row.sort(right
                        ? Comparator.comparingInt((Box b) -> -b.midX())
                        : Comparator.comparingInt(b -> b.midX()));
                for (int k = 0; k < row.size(); k++) out.set(i + k, row.get(k));
            }
            i = j;
        }
        return out;
    }
}
