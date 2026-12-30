package com.freeslide;

/**
 * The voices the Live model accepts, and the picker's arithmetic.
 *
 * The names and the one-line descriptions are Google's, from "Configure language and voice" in the
 * Gemini Live API documentation (docs.cloud.google.com, published 2026-12-23): the voice is set in
 * {@code speechConfig.voiceConfig.prebuiltVoiceConfig.voiceName}, and there are thirty prebuilt voices.
 * Nothing here is invented: a name that is not in this list is never sent.
 *
 * The picker's rules are plain Java so they are tested without a phone: dragging previews, releasing
 * past 40% of the width or with a fling commits, anything else restores, and only a commit is saved.
 */
public final class Voices {

    /** One documented voice. */
    public static final class Option {
        public final String name;
        public final String description;

        Option(String name, String description) {
            this.name = name;
            this.description = description;
        }
    }

    /** The thirty prebuilt voices, with the description Google gives each one. */
    public static final Option[] OPTIONS = {
            new Option("Zephyr", "Bright"),
            new Option("Kore", "Firm"),
            new Option("Orus", "Firm"),
            new Option("Autonoe", "Bright"),
            new Option("Umbriel", "Easy-going"),
            new Option("Erinome", "Clear"),
            new Option("Laomedeia", "Upbeat"),
            new Option("Schedar", "Even"),
            new Option("Achird", "Friendly"),
            new Option("Sadachbia", "Lively"),
            new Option("Puck", "Upbeat"),
            new Option("Fenrir", "Excitable"),
            new Option("Aoede", "Breezy"),
            new Option("Enceladus", "Breathy"),
            new Option("Algieba", "Smooth"),
            new Option("Algenib", "Gravelly"),
            new Option("Achernar", "Soft"),
            new Option("Gacrux", "Mature"),
            new Option("Zubenelgenubi", "Casual"),
            new Option("Sadaltager", "Knowledgeable"),
            new Option("Charon", "Informative"),
            new Option("Leda", "Youthful"),
            new Option("Callirrhoe", "Easy-going"),
            new Option("Iapetus", "Clear"),
            new Option("Despina", "Smooth"),
            new Option("Rasalgethi", "Informative"),
            new Option("Alnilam", "Firm"),
            new Option("Pulcherrima", "Forward"),
            new Option("Vindemiatrix", "Gentle"),
            new Option("Sulafat", "Warm"),
    };

    /** Where the picker starts when nothing has been chosen. */
    public static final int DEFAULT_INDEX = 0;

    /** Releasing past this share of the width commits the page. */
    public static final float COMMIT_FRACTION = 0.4f;
    /** A fling faster than this commits, in pixels per second. */
    public static final float FLING_PX_PER_S = 900f;

    private Voices() {
    }

    public static int count() {
        return OPTIONS.length;
    }

    public static String name(int index) {
        return index >= 0 && index < OPTIONS.length ? OPTIONS[index].name : "";
    }

    public static String description(int index) {
        return index >= 0 && index < OPTIONS.length ? OPTIONS[index].description : "";
    }

    /** True when Google documents this name. A name that is not documented is never sent. */
    public static boolean valid(String name) {
        if (name == null) return false;
        String n = name.trim();
        for (Option o : OPTIONS) if (o.name.equals(n)) return true;
        return false;
    }

    public static int indexOf(String name) {
        if (name == null) return DEFAULT_INDEX;
        String n = name.trim();
        for (int i = 0; i < OPTIONS.length; i++) if (OPTIONS[i].name.equals(n)) return i;
        return DEFAULT_INDEX;
    }

    /** The index to preview while the finger is down, from the drag and the page width. */
    public static int preview(int current, float dragPx, float widthPx) {
        if (widthPx <= 0f) return current;
        // Symmetric about zero: half a page in either direction previews the neighbour on that side.
        int steps = (int) Math.floor(Math.abs(dragPx) / widthPx + 0.5f);
        int next = current + (dragPx < 0 ? steps : -steps);
        if (next < 0) next = 0;
        if (next > OPTIONS.length - 1) next = OPTIONS.length - 1;
        return next;
    }

    /**
     * The page a release lands on: the previewed page when the drag passed 40% of the width or the fling
     * was fast enough, otherwise the page it started on.
     */
    public static int released(int current, int previewed, float dragPx, float velocityPxPerS, float widthPx) {
        if (widthPx <= 0f) return current;
        boolean farEnough = Math.abs(dragPx) >= COMMIT_FRACTION * widthPx;
        boolean flung = Math.abs(velocityPxPerS) >= FLING_PX_PER_S;
        return (farEnough || flung) ? previewed : current;
    }

    /**
     * The speech configuration for the Live setup, as the JSON Google documents. Empty when no voice is
     * chosen, so the payload is exactly what it was before this existed.
     */
    public static String setupJson(String voiceName) {
        if (!valid(voiceName)) return "";
        return "{\"voiceConfig\":{\"prebuiltVoiceConfig\":{\"voiceName\":\"" + voiceName.trim() + "\"}}}";
    }
}
