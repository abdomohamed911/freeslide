package com.freeslide;

import java.util.Locale;

/**
 * The duration the owner asked for, against the timer that is on the screen.
 *
 * A run was asked for 7 minutes and set 8 minutes 13 seconds, and it passed, because the check only asked that
 * the answer carried some value. Another set 7 seconds instead of 7 minutes, and the screen looked right. A
 * duration is a number the owner will rely on without checking, so it is compared, not counted as present.
 *
 * Plain Java, no Android: the parsing and the comparison are what is worth testing.
 */
public final class Timers {

    private Timers() {
    }

    /** True when the goal asks for a timer or a countdown. */
    public static boolean asks(String goal) {
        if (goal == null) return false;
        String g = goal.toLowerCase(Locale.US);
        return g.contains("timer") || g.contains("countdown") || g.contains("count down");
    }

    /** The seconds the owner asked for, or 0 when the goal names no duration. */
    public static int asked(String goal) {
        if (!asks(goal)) return 0;
        String g = goal.toLowerCase(Locale.US);
        int seconds = 0;
        seconds += part(g, "hours?|hrs?|h", 3600);
        seconds += part(g, "minutes?|mins?|m", 60);
        seconds += part(g, "seconds?|secs?|s", 1);
        return seconds;
    }

    /** One "<number> <unit>" in the text, in seconds, or 0. */
    private static int part(String text, String units, int each) {
        // One family of words per unit, so "7 minute" is counted once and not again as "7 min".
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d{1,4})\\s*(?:" + units + ")\\b").matcher(text);
        int total = 0;
        while (m.find()) {
            try {
                total += Integer.parseInt(m.group(1)) * each;
            } catch (Throwable ignored) {
            }
        }
        return total;
    }

    /**
     * The countdown shown on the screen, in seconds, or 0 when the screen shows none.
     *
     * It reads the two shapes a countdown takes: h:mm:ss or m:ss, and "N seconds"/"N minutes" in a sentence like
     * Clock's "Timer for 7 seconds".
     */
    public static int shown(String screenText) {
        if (screenText == null || screenText.isEmpty()) return 0;
        String low = screenText.toLowerCase(Locale.US);
        // Clock's own row for the timer it is running is a sentence: "Timer for 7 minutes". That row is the timer. A
        // bare m:ss on the same screen may be an alarm, a recent timer or a row from another tab, and on the owner's
        // phone the reading took 3:40 (220 seconds) from somewhere else while the timer the app had just set was
        // seven minutes. The named row wins, and the bare times are only used when there is no named row at all.
        java.util.regex.Matcher named = java.util.regex.Pattern
                .compile("timer for (\\d{1,4})\\s*(hours?|hrs?|minutes?|mins?|seconds?|secs?)").matcher(low);
        if (named.find()) {
            try {
                int n = Integer.parseInt(named.group(1));
                String u = named.group(2);
                int each = u.startsWith("h") ? 3600 : u.startsWith("m") ? 60 : 1;
                if (n > 0) return n * each;
            } catch (Throwable ignored) {
            }
        }
        // Clock's setup screen writes the digits apart: "00 07 00" is 0 hours 7 minutes 0 seconds, and the colon
        // pattern below never saw it. A screen holding a typed 7 minutes therefore read as no timer at all, and the
        // run closed with "a 7 minute timer is set and running" over a setup sheet with Start untouched. The spaced
        // form is only read on a screen that is about a timer or carries a Start button, so an alarm list or the
        // clock face cannot supply the number.
        if (low.contains("timer") || low.contains("start")) {
            java.util.regex.Matcher spaced = java.util.regex.Pattern
                    .compile("(?<!\\d)(\\d{1,2})\\s+(\\d{2})\\s+(\\d{2})(?!\\d)").matcher(screenText);
            int spacedBest = 0;
            while (spaced.find()) {
                int h = Integer.parseInt(spaced.group(1));
                int m = Integer.parseInt(spaced.group(2));
                int sec = Integer.parseInt(spaced.group(3));
                int v = h * 3600 + m * 60 + sec;
                if (v > spacedBest) spacedBest = v;
            }
            if (spacedBest > 0) return spacedBest;
        }
        java.util.regex.Matcher clock = java.util.regex.Pattern
                .compile("(\\d{1,2}):(\\d{2})(?::(\\d{2}))?").matcher(screenText);
        int best = 0;
        while (clock.find()) {
            try {
                int a = Integer.parseInt(clock.group(1));
                int b = Integer.parseInt(clock.group(2));
                int c = clock.group(3) == null ? -1 : Integer.parseInt(clock.group(3));
                int secs = c >= 0 ? a * 3600 + b * 60 + c : a * 60 + b;
                if (secs > best) best = secs;
            } catch (Throwable ignored) {
            }
        }
        if (best > 0) return best;
        String lower = screenText.toLowerCase(Locale.US);
        int secs = 0;
        secs += part(lower, "hours?|hrs?|h", 3600);
        secs += part(lower, "minutes?|mins?|m", 60);
        secs += part(lower, "seconds?|secs?|s", 1);
        return secs;
    }

    /**
     * What is wrong with the timer on screen, in plain words, or empty when it matches or there is nothing to check.
     *
     * A countdown only ever reads at or below what was set, minus whatever has already run, so the value on screen
     * has to sit between "the duration minus the run so far" and "the duration". Eight minutes thirteen for seven
     * minutes is above it and seven seconds is below it, and both are refused.
     */
    public static String problem(String goal, String screenText, int elapsedSec) {
        int want = asked(goal);
        if (want <= 0) return "";
        int got = shown(screenText);
        if (got <= 0) return "";
        // The digits being right is not the timer running. On the owner's phone the run typed 00 07 00, left Start
        // untouched, and reported "7 minute timer is set and running" with the setup screen still up and the button
        // still saying Start. A setup screen has a Start button and no countdown row; a running timer has its own row
        // and no Start.
        String flat = screenText == null ? "" : screenText.toLowerCase(Locale.US);
        boolean startShown = flat.contains("\"start\"") || flat.contains(" start ") || flat.endsWith(" start")
                || flat.contains("[button] \"start");
        boolean runningRow = flat.contains("timer for ") || flat.contains("pause") || flat.contains("resume");
        if (startShown && !runningRow) {
            return "The timer reads " + words(got) + " but it has not been started: the Start button is still on the "
                    + "screen. Press Start, then read the countdown back, and only then write done.";
        }
        // The value has to belong to the timer the owner asked for, started a moment ago. Allowing the whole run's
        // elapsed time as slack let any older timer of the same length count: the owner's phone held a 7m timer at
        // 04:59 from an earlier attempt and the done line passed on it while the run was pressing a 5 minute preset.
        int high = want + 5;
        int low = Math.max(0, want - 45);
        if (got <= high && got >= low) return "";
        if (flat.contains("expired") || flat.contains("\u221200:") || flat.contains("-00:")) {
            return "The screen shows an expired or finished countdown, not the " + words(want) + " timer the owner asked "
                    + "for. Start one timer of exactly that length and read its countdown back before writing done.";
        }
        return "The owner asked for " + words(want) + " and the screen shows " + words(got)
                + ". That is not the duration he asked for. Set it again so the timer reads what he asked for, read"
                + " the number back, and only then start it. If the app cannot be made to take the number, write fail"
                + " and say so: a timer of the wrong length is worse than none.";
    }

    /**
     * The duration of a row that is actually about a timer, or 0 when no row is.
     *
     * The read-back after a system request kept quoting numbers that belong to something else on the phone: 220, 226
     * and 245 seconds in three rounds, none of them the timer. A row that says "Timer" is the timer; anything else on
     * that screen is an alarm, a recent timer, the time of day or a keyboard hint, and using it is how a run was told
     * it had set 3:40 when it had set nothing.
     */
    public static int timerRow(String text) {
        if (text == null || text.isEmpty()) return 0;
        for (String row : text.split("\\n")) {
            String r = row.toLowerCase(Locale.US);
            if (!r.contains("timer")) continue;
            int n = shown(row);
            if (n > 0) return n;
        }
        return 0;
    }

    /**
     * The seconds a goal asks the system to set, or 0 when this is not that kind of task.
     *
     * Only a timer the owner named. An alarm, a stopwatch, or a timer with no number in it is not this path.
     */
    public static int wanted(String goal) {
        if (goal == null) return 0;
        String g = goal.toLowerCase(Locale.US);
        if (g.contains("alarm") || g.contains("stopwatch") || g.contains("stop watch")) return 0;
        if (!g.contains("timer") && !g.contains("countdown") && !g.contains("count down")) return 0;
        return asked(goal);
    }

    /** What to tell the model once the system has been asked, in one line. */
    public static String told(int seconds) {
        return "The timer was set through the system for " + words(seconds) + ", so do not set it again and do not "
                + "touch the keypad. The Clock screen is in front: read the countdown, then write done with the "
                + "number you read.";
    }

    /**
     * What the model is told once the system has been asked, checked against what the screen actually shows.
     *
     * The Clock app on this phone answers the system request by opening its timer screen at 00:00:00 without a
     * duration, and the run was told "the timer was set through the system ... do not touch the keypad". It then read
     * no countdown and pressed Start on an empty timer, which changed nothing twice and ended the task on the
     * no-progress guard. The line has to match the screen, not the intent.
     */
    public static String afterIntent(int wanted, int shown) {
        return afterIntent(wanted, shown, true);
    }

    /**
     * The same, told whether the app can see the timer at all.
     *
     * The device round on 1.44.97 showed two real 7-minute timers, started at the exact moments the app asked the
     * system for them, while the app logged "the screen shows 0s of 420s asked" and set a second one by hand. The
     * request works; the read-back did not have a way to see it. When the app cannot see the timer, it says so and
     * tells the run not to duplicate it.
     */
    public static String afterIntent(int wanted, int shown, boolean canSee) {
        if (wanted <= 0) return "";
        if (shown == wanted) return told(wanted);
        if (!canSee) {
            return "The system was asked for " + words(wanted) + " and the request went out. This phone gives the app "
                    + "no way to read the timer back (notification access is off), so do not set a second one: open "
                    + "Clock, look at the Timers list, and if a " + words(wanted) + " timer is counting down there, "
                    + "that is the one, and report done with the number you read.";
        }
        if (shown <= 0) {
            return "The system request did not put a duration in the timer: the screen still shows 00:00:00. Set it "
                    + "on the keypad now, for " + words(wanted) + ", and press Start only after the digits are in. "
                    + "A Start pressed on an empty timer does nothing.";
        }
        return "The timer on the screen reads " + words(shown) + " but the owner asked for " + words(wanted)
                + ". Correct it before anything else, and do not report done until it reads " + words(wanted) + ".";
    }

    /** What the model is told when the system path was not available at all. */
    public static String onScreen(int wanted) {
        return "The timer could not be asked of the system on this phone, so set it on the Clock screen: enter "
                + words(wanted) + " on the keypad, then press Start. Do not press Start before the digits are in.";
    }

    /**
     * Why pressing Start on a timer with no duration is refused, or "" when the press is something else.
     *
     * A press that changes nothing is not free: it costs a step and, repeated, ends the run on the guard that stops a
     * loop. The duration is the task here, so the press is refused with the thing to do instead.
     */
    public static String emptyStart(String goal, String cmd, String label, String screenText) {
        if (!asks(goal)) return "";
        String c = cmd == null ? "" : cmd.toLowerCase(Locale.US);
        if (!c.equals("press") && !c.equals("tap") && !c.equals("click")) return "";
        String l = label == null ? "" : label.toLowerCase(Locale.US);
        if (!l.contains("start")) return "";
        if (shown(screenText) > 0) return "";
        return "the timer has no duration in it yet, so Start would do nothing. Enter " + words(asked(goal))
                + " on the keypad first, then press Start";
    }

    /** Seconds as the words a person reads: 7 minutes, 8 minutes 13 seconds. */
    /**
     * The length a control's own words name, in seconds, or 0 when it names none.
     *
     * "Start 5 minutes timer", "5m", "10 min" and "1 hour" are the shapes Clock uses on its presets. A control that
     * names a length is a preset, and a preset that does not match the goal sets a timer nobody asked for.
     */
    public static int named(String label) {
        if (label == null || label.isEmpty()) return 0;
        String low = label.toLowerCase(Locale.US);
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d{1,4})\\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\\b").matcher(low);
        if (!m.find()) return 0;
        try {
            int n = Integer.parseInt(m.group(1));
            String u = m.group(2);
            int each = u.startsWith("h") ? 3600 : u.startsWith("m") ? 60 : 1;
            return n * each;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static String words(int seconds) {
        if (seconds <= 0) return "no time";
        int h = seconds / 3600;
        int m = (seconds % 3600) / 60;
        int s = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append(h == 1 ? " hour" : " hours");
        if (m > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(m).append(m == 1 ? " minute" : " minutes");
        }
        if (s > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(s).append(s == 1 ? " second" : " seconds");
        }
        return sb.toString();
    }
}
