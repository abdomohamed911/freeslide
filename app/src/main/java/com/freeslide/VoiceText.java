package com.freeslide;

/**
 * The words on the voice screen.
 *
 * The state text is the call's own state, word for word: no friendly paraphrase, because a paraphrase
 * is the app's opinion and the state is the fact. Only the caption's letter case changes.
 *
 * Plain Java, no Android, so the rule is tested.
 */
public final class VoiceText {

    private VoiceText() {
    }

    /** The caption under the orb: the state's own name, with spaces instead of underscores. */
    public static String caption(String state) {
        String s = state == null ? "ERROR" : state.trim().toUpperCase(java.util.Locale.ROOT);
        return s.replace('_', ' ');
    }

    /** The label on the action button a state carries, or empty when it carries none. */
    public static String action(String state) {
        String s = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
        switch (s) {
            case "SETUP":
                return "Open setup";
            case "NEEDS_PERMISSION":
                return "Grant it";
            case "ERROR":
                return "Try again";
            default:
                return "";
        }
    }

    /** The pause control's label: it says what the tap will do, from the state it is in. */
    public static String pauseLabel(String state) {
        String s = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
        return "PAUSED".equals(s) ? "Resume" : "Pause";
    }
}
