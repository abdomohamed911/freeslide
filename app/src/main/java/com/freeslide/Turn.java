package com.freeslide;

/**
 * When a voice in the room is a question for the app, and when it is not.
 *
 * A device round had the call answer a Polish sentence nobody had addressed to it: it heard room speech and
 * treated it as a question. A volume threshold cannot tell a person talking to a phone from two people
 * talking to each other, so the decision is made with the words: the model is told to answer only what was
 * meant for it, and to stay silent otherwise.
 */
public final class Turn {

    /** The rule added to the live call's instructions. Plain words, because a model reads them. */
    public static final String RULE =
            "In a live call, answer only when the words were meant for you.\n"
            + "- If the owner is talking to someone else in the room, or the sound was not speech meant for "
            + "you, say nothing at all. Do not answer it, do not greet it, do not translate it.\n"
            + "- Once you start answering, finish the answer. Sound in the room does not shorten it; only the "
            + "owner stopping you does.\n"
            + "- Never change the language of a call. If the words were in another language and were not "
            + "meant for you, that is exactly the case where you stay quiet.";

    private Turn() {
    }

    /** True when the words look addressed to the app rather than to the room. Used for the journal only. */
    public static boolean looksAddressed(String heard) {
        String h = heard == null ? "" : heard.trim().toLowerCase(java.util.Locale.ROOT);
        if (h.isEmpty()) return false;
        if (h.endsWith("?")) return true;
        String[] to = {"you ", "your ", "freeslide", "can you", "could you", "would you", "tell me", "show me",
                "do you", "are you", "what is", "what's", "how do i", "help me"};
        for (String s : to) {
            if (h.contains(s)) return true;
        }
        return false;
    }

    /** The line the transcript gets when the words looked meant for the app and no answer came back. */
    public static String noAnswer(String heard) {
        String h = heard == null ? "" : heard.trim().replace('\n', ' ');
        if (h.length() > 100) h = h.substring(0, 100) + "\u2026";
        return "heard: " + h + " - no answer came back";
    }

    /** The line the transcript gets when a voice was heard and was not for the app. */
    public static String notForMe(String heard) {
        String h = heard == null ? "" : heard.trim().replace('\n', ' ');
        if (h.length() > 100) h = h.substring(0, 100) + "\u2026";
        return "heard: " + h + " - not for me";
    }
}
