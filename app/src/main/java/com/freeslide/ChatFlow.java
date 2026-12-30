package com.freeslide;

/**
 * The one rule the chat screen needs that is not drawing: when to show the three dots.
 *
 * The dots are not a progress bar and not a guess. They say one thing: the owner has spoken, the run is
 * still going, and no text has come back yet. The moment any text arrives, the dots go.
 *
 * Plain Java, no Android.
 */
public final class ChatFlow {

    private ChatFlow() {
    }

    /** True when the last thing said was the owner's and the run has not answered yet. */
    public static boolean awaitingReply(String state, String lastWho) {
        String s = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
        boolean running = s.equals("RUNNING") || s.equals("WAITING");
        boolean ownerSpokeLast = "you".equals(lastWho == null ? "" : lastWho.trim().toLowerCase(java.util.Locale.ROOT));
        return running && ownerSpokeLast;
    }
}
