package com.freeslide;

import java.util.List;

/**
 * What the model is allowed to forget.
 *
 * This is the part of a run that decides which messages survive the trim and what every step is
 * shown. It has no Android in it on purpose: it is the logic that was silently losing the task, and
 * it can be compiled and tested on its own with plain javac.
 */
public final class Convo {

    /** How many messages the conversation keeps before the oldest step is dropped. */
    public static final int KEEP = 12;
    /** How much of an old step message survives, in characters. */
    public static final int OLD_KEEP = 600;

    private Convo() {
    }

    /**
     * Drops the oldest step messages and shortens the older ones, so a long run does not grow the
     * conversation without limit.
     *
     * @param header how many messages at the front are not steps: system, history, the task, lessons
     */
    public static void trim(List<Msg> msgs, int header) {
        // The front of the conversation is not a step: the system prompt, the chat history, the task
        // and the lessons stay where they are. Trimming from index 2 removed the TASK as soon as there
        // was any history in front of it, and a run that lost its task carried on doing something else.
        int pinned = Math.max(0, Math.min(header, msgs.size()));
        while (msgs.size() > KEEP && msgs.size() > pinned) {
            msgs.remove(pinned);
        }
        int keepFrom = Math.max(pinned, msgs.size() - 2);
        for (int i = pinned; i < keepFrom; i++) {
            Msg m = msgs.get(i);
            if (m.image != null) {
                msgs.set(i, new Msg(m.role, m.text, null));
                continue;
            }
            if (m.text != null && m.text.length() > OLD_KEEP) {
                msgs.set(i, new Msg(m.role, m.text.substring(0, OLD_KEEP) + "\n(older step, cut)", null));
            }
        }
    }

    /** What the model is shown at the top of every step. */
    public static String observation(String goal, String body) {
        // The goal goes into every step as well as staying pinned: a model that has been trimmed is
        // still being asked the same thing, and it should never have to remember what that was.
        StringBuilder sb = new StringBuilder();
        if (goal != null && !goal.trim().isEmpty()) {
            sb.append("THE TASK, still the same one: ").append(goal.trim()).append("\n\n");
        }
        sb.append(body == null ? "" : body);
        return sb.toString();
    }
}
