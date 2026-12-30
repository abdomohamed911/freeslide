package com.freeslide;

/**
 * The colour tokens, in one place, so the palette can be checked without a phone.
 *
 * The two resource files hold the values the app draws with; this holds the same values so a plain Java
 * test can measure their contrast. TokenTest fails if the two ever disagree, so this cannot drift into a
 * second, decorative copy of the palette.
 *
 * Plain Java, no Android.
 */
public final class Tokens {

    /** One theme's palette. */
    public static final class Palette {
        public final String bg, surface, surface2, text, textDim, line, accent, danger, good, warn;

        public Palette(String bg, String surface, String surface2, String text, String textDim,
                       String line, String accent, String danger, String good, String warn) {
            this.bg = bg;
            this.surface = surface;
            this.surface2 = surface2;
            this.text = text;
            this.textDim = textDim;
            this.line = line;
            this.accent = accent;
            this.danger = danger;
            this.good = good;
            this.warn = warn;
        }
    }

    public static final Palette LIGHT = new Palette(
            "#FFFFFF", "#F4F4F4", "#ECECEC", "#0D0D0D", "#6B6B6B", "#E5E5E5",
            "#0A6CDB", "#C8261B", "#146C37", "#8A5A00");

    public static final Palette DARK = new Palette(
            "#000000", "#171717", "#242424", "#F5F5F5", "#9B9B9B", "#2E2E2E",
            "#4DA3FF", "#FF5449", "#4ADE80", "#FBBF24");

    private Tokens() {
    }

    /** WCAG relative luminance of a #RRGGBB colour. */
    public static double luminance(String hex) {
        int[] c = rgb(hex);
        double r = channel(c[0]);
        double g = channel(c[1]);
        double b = channel(c[2]);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    /** WCAG contrast ratio between two #RRGGBB colours, from 1.0 to 21.0. */
    public static double contrast(String a, String b) {
        double la = luminance(a);
        double lb = luminance(b);
        double hi = Math.max(la, lb);
        double lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    static int[] rgb(String hex) {
        String h = hex == null ? "" : hex.trim();
        if (h.startsWith("#")) h = h.substring(1);
        if (h.length() != 6) throw new IllegalArgumentException("not a #RRGGBB colour: " + hex);
        return new int[]{
                Integer.parseInt(h.substring(0, 2), 16),
                Integer.parseInt(h.substring(2, 4), 16),
                Integer.parseInt(h.substring(4, 6), 16)};
    }

    static double channel(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }
}
