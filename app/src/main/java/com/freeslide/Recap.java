package com.freeslide;

import java.util.ArrayList;
import java.util.List;

/**
 * The Recap numbers, from what the phone actually stores and nothing else.
 *
 * The audit behind this class: the device keeps the last twenty runs (goal, outcome, steps, seconds and
 * the time) in preferences, the chats and their messages, the saved lessons, and the credit ledger. It
 * does not keep a per-day history, a per-app count, or a count of blocked actions beyond the run that is
 * happening now. So the cards are built only from the four things that exist, and a card whose number is
 * zero is left out rather than shown as a zero or invented.
 *
 * Plain Java, no Android, so the arithmetic is tested.
 */
public final class Recap {

    /** One round card: a number and what it counts. */
    public static final class Card {
        public final String value;
        public final String label;

        Card(String value, String label) {
            this.value = value;
            this.label = label;
        }
    }

    public static final int MAX_CARDS = 6;

    private Recap() {
    }

    /**
     * The cards, in the order they are shown. A zero is not a card.
     *
     * @param runs     how many runs are stored
     * @param done     how many of them ended done
     * @param stopped  how many were stopped
     * @param failed   how many failed
     * @param days     how many different days those runs fall on
     * @param lessons  how many lessons are saved
     */
    public static List<Card> cards(int runs, int done, int stopped, int failed, int days, int lessons) {
        List<Card> out = new ArrayList<>();
        if (runs > 0) out.add(new Card(String.valueOf(runs), runs == 1 ? "run" : "runs"));
        if (done > 0) out.add(new Card(String.valueOf(done), "finished"));
        if (stopped > 0) out.add(new Card(String.valueOf(stopped), "stopped"));
        if (failed > 0) out.add(new Card(String.valueOf(failed), "failed"));
        if (days > 0) out.add(new Card(String.valueOf(days), days == 1 ? "day" : "days"));
        if (lessons > 0) out.add(new Card(String.valueOf(lessons), lessons == 1 ? "lesson" : "lessons"));
        if (out.size() > MAX_CARDS) return out.subList(0, MAX_CARDS);
        return out;
    }

    /** The sentence the mist hides, and it is a real one. */
    public static String fact(int runs, int days) {
        if (runs <= 0) return "No runs yet. The first one will show up here.";
        if (days <= 1) return "You have run " + runs + (runs == 1 ? " task" : " tasks") + " in a single day.";
        return "You have run " + runs + (runs == 1 ? " task" : " tasks") + " across " + days + " days.";
    }

    /** The count of runs whose outcome line starts with the given word. */
    public static int countOutcome(List<String> outcomes, String prefix) {
        if (outcomes == null || prefix == null) return 0;
        int n = 0;
        for (String o : outcomes) {
            if (o == null) continue;
            if (o.trim().toLowerCase(java.util.Locale.ROOT).startsWith(prefix.toLowerCase(java.util.Locale.ROOT))) n++;
        }
        return n;
    }

    /** How many different days a set of timestamps falls on. */
    public static int distinctDays(List<Long> times) {
        if (times == null) return 0;
        java.util.Set<Long> days = new java.util.HashSet<>();
        for (Long t : times) {
            if (t == null || t <= 0) continue;
            days.add(t / 86_400_000L);
        }
        return days.size();
    }
}
