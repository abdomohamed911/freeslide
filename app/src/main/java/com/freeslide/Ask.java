package com.freeslide;

import java.util.Locale;

/**
 * The words a person reads before saying yes.
 *
 * On the phone the ask arrived as machine words: a notification reading
 *   deleting something (this deletes something: "#4 [Button] "Delete" id=delete_button @1...)
 * which names a list index, a widget class, an id and a point. None of that is a question, and none of it
 * belongs in front of the owner. This turns the same reason into a sentence, and leaves the raw line to
 * the journal, where the record needs it.
 */
public final class Ask {

    private Ask() {
    }

    /** The question, from the reason the gate produced. Never an id, an index or a coordinate. */
    public static String question(String reason) {
        String r = reason == null ? "" : reason.trim();
        if (r.isEmpty()) return "Do this?";
        // A reason is a record, not a question: a long sentence from somewhere else must never become the card.
        if (r.length() > 120) return "Do this?";
        int colon = r.indexOf(':');
        String head = (colon > 0 ? r.substring(0, colon) : r).toLowerCase(Locale.ROOT);
        String label = label(r);
        String verb;
        if (head.contains("delet") || head.contains("wipe")) verb = "Delete";
        else if (head.contains("send")) verb = "Send";
        else if (head.contains("pay") || head.contains("money") || head.contains("spend")) verb = "Pay";
        else if (head.contains("call")) verb = "Call";
        else if (head.contains("install")) verb = "Install";
        else if (head.contains("permission")) verb = "Allow";
        else if (head.contains("uninstall")) verb = "Uninstall";
        else verb = "Do";
        if (verb.equals("Do")) return label.isEmpty() ? "Do this?" : "Do this: " + label + "?";
        if (label.isEmpty()) return verb + " this?";
        return verb + " this? The control says \"" + label + "\".";
    }

    /**
     * The control's own words: the first quoted label in the raw line that reads like words rather than
     * machine detail. A line can carry several quoted pieces, and the first one is not always the label.
     */
    public static String label(String raw) {
        if (raw == null) return "";
        int from = 0;
        while (true) {
            int a = raw.indexOf('"', from);
            if (a < 0) return "";
            int b = raw.indexOf('"', a + 1);
            if (b <= a + 1) return "";
            String s = raw.substring(a + 1, b).trim();
            from = b + 1;
            if (s.isEmpty() || s.startsWith("#") || s.contains("[") || s.contains("id=") || s.contains("@")) {
                continue;
            }
            return s.length() > 60 ? s.substring(0, 60) + "\u2026" : s;
        }
    }

    /**
     * What the chat says when the owner says no.
     *
     * A no used to end the run as a bare "failed" chip, which reads as a crash. It is not a failure: the
     * run stopped because he decided, and the sentence says what did not happen.
     */
    public static String refused(String question) {
        String q = question == null ? "" : question.trim().toLowerCase(Locale.ROOT);
        String what;
        if (q.startsWith("delete")) what = "nothing was deleted";
        else if (q.startsWith("send")) what = "nothing was sent";
        else if (q.startsWith("pay")) what = "nothing was paid";
        else if (q.startsWith("call")) what = "no call was made";
        else if (q.startsWith("uninstall")) what = "nothing was uninstalled";
        else if (q.startsWith("install")) what = "nothing was installed";
        else if (q.startsWith("allow")) what = "no permission was given";
        else what = "nothing was done";
        String label = label(question);
        String said = label.isEmpty() ? "" : " The control says \"" + label + "\".";
        return "Stopped: you said no, so " + what + "." + said;
    }

    /** The record line: the question a person saw, and the raw reason the gate gave. */
    public static String journal(String question, String reason) {
        String raw = reason == null ? "" : reason.trim();
        if (raw.length() > 90) raw = raw.substring(0, 90) + "\u2026";
        return "ask: " + question + " [" + raw + "]";
    }
}
