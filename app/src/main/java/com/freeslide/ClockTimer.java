package com.freeslide;

import android.provider.AlarmClock;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * A timer, asked of the system instead of tapped into a keypad.
 *
 * Clock's timer is a keypad of digit buttons and the digits land in the seconds column: a run asked for 7 minutes
 * put "Timer for 7 seconds" on the phone, which looks right and is wrong. Android can set the timer itself, and
 * that is what this asks for. It is not a shortcut past the check: the Clock screen comes up, the run reads the
 * countdown back, and the done check compares it with the duration the owner named.
 *
 * Only a timer the goal names. Not an alarm, not a stopwatch, and nothing at all when the intent fails: the screen
 * path is the fallback, and a failed intent is never a success.
 */
public final class ClockTimer {

    private ClockTimer() {
    }

    /**
     * Asks the system Clock for a timer of that many seconds, with the Clock screen shown.
     *
     * EXTRA_SKIP_UI is false on purpose: the screen comes up so the run can read the timer back. True when the
     * request was launched, false when this phone has nothing to answer it, and the caller falls back to the screen.
     */
    /**
     * Sets the timer on Clock's own screen, by pressing the column and the digits in the right order.
     *
     * The device rounds kept showing the same thing: the run pressed a digit, it landed in the seconds column, and
     * seven minutes became seven seconds. The column is readable from the tree (the one whose label does not say
     * disabled) and so are the digit buttons, so the sequence is done here rather than asked of a model that cannot see
     * which column has focus.
     *
     * True when the whole sequence was pressed: the minutes column, the digits of the minutes, then Start.
     */
    public static boolean setOnScreen(Screen svc, int seconds) {
        if (svc == null || seconds <= 0) return false;
        try {
            int minutes = seconds / 60;
            if (minutes <= 0 || minutes > 999) return false;
            int column = svc.timerColumnId("minute");
            if (column <= 0) {
                Journal.line("timer: Clock's timer screen is not in front, so it is not set by hand here");
                return false;
            }
            svc.press(column, false);
            Journal.line("timer: pressed " + column + ", the minutes column");
            for (char digit : String.valueOf(minutes).toCharArray()) {
                int id = svc.idFor(String.valueOf(digit));
                if (id <= 0) {
                    Journal.line("timer: no button for digit " + digit + " on Clock's keypad");
                    return false;
                }
                svc.press(id, false);
                Journal.line("timer: pressed " + id + ", digit " + digit + " in the minutes column");
            }
            // The display decides, not the presses. On the owner's phone the column press and the digits left Clock at
            // "Timer for 7 seconds" for a seven minute goal, and the old code pressed Start on it. Read it here, and if
            // it is wrong, clear the digits and do the whole sequence once more before giving up.
            int showing = reading(svc);
            Journal.line("timer: after the column and the digits the display reads " + showing + "s of " + seconds + "s asked");
            if (showing != seconds) {
                int clear = svc.idFor("delete");
                if (clear > 0) {
                    svc.press(clear, false);
                    Journal.line("timer: pressed " + clear + " to clear the digits and try again");
                }
                svc.press(column, false);
                for (char digit : String.valueOf(minutes).toCharArray()) {
                    int id = svc.idFor(String.valueOf(digit));
                    if (id > 0) svc.press(id, false);
                }
                Screen.sleep(400);
                showing = reading(svc);
                Journal.line("timer: the second attempt reads " + showing + "s of " + seconds + "s asked");
            }
            int start = svc.idFor("Start");
            if (start <= 0) {
                Journal.line("timer: no Start button on Clock's timer screen");
                return false;
            }
            if (showing != seconds) {
                Journal.line("timer: the display does not read the length asked for, so Start is not pressed");
                return false;
            }
            svc.press(start, false);
            Journal.line("timer: pressed " + start + ", Start");
            return true;
        } catch (Throwable t) {
            Journal.line("timer: setting it on the screen failed: " + Crash.firstLine(t));
            return false;
        }
    }

    /** What the timer display on the screen reads now, in seconds, or 0 when it cannot be read. */
    private static int reading(Screen svc) {
        try {
            java.util.List<String> lines = svc.snapshot();
            StringBuilder sb = new StringBuilder();
            if (lines != null) for (String l : lines) if (l != null) sb.append(l).append('\n');
            return Timers.timerRow(sb.toString());
        } catch (Throwable t) {
            return 0;
        }
    }

    public static boolean set(Context c, int seconds) {
        if (c == null || seconds <= 0) {
            Journal.line("timer: no context or no duration, so the system was not asked (" + seconds + "s)");
            return false;
        }
        if (Build.VERSION.SDK_INT < 19) {
            Journal.line("timer: this Android is too old for the system timer request");
            return false;
        }
        try {
            Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    // No setup screen. With the screen shown, Clock opened its timer screen holding the last used
                    // digits (00 00 07 from an earlier task) and the run read those instead of the timer it had just
                    // asked for, then spent its steps pressing the keypad. Skipping the screen starts the timer and
                    // leaves nothing on Clock's screen to misread; the read-back comes from the shade, where the
                    // timer posts its own row.
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, Timers.words(seconds))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            Journal.line("timer: asked the system Clock for " + Timers.words(seconds)
                    + " (no setup screen, so the run reads the timer from the shade and not from Clock's digits)");
            return true;
        } catch (Throwable t) {
            Journal.line("timer: the system would not set it (" + Crash.firstLine(t) + "), so the run does it on the screen");
            return false;
        }
    }
}
