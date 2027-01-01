package com.freeslide;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/** Reads the last few notifications when the model asks for them. Optional. */
public class NotifSvc extends NotificationListenerService {

    private static volatile NotifSvc I;
    private static final List<String> RECENT = new ArrayList<>();

    @Override
    public void onListenerConnected() {
        I = this;
        // A notification that was already on the shade when the app started was never "posted" to this
        // listener, so a question about the phone answered "there are no new notifications" with a live
        // timer sitting on the lock screen. The shade is read as it is now, at the moment it connects.
        seedFromShade();
    }

    /** Fills the list from what is on the shade right now. */
    private void seedFromShade() {
        try {
            StatusBarNotification[] live = getActiveNotifications();
            if (live == null) return;
            int added = 0;
            for (StatusBarNotification sbn : live) {
                if (sbn == null) continue;
                String line = lineOf(sbn);
                if (line.isEmpty()) continue;
                synchronized (RECENT) {
                    if (RECENT.contains(line)) continue;
                    RECENT.add(line);
                    added++;
                    while (RECENT.size() > 12) RECENT.remove(RECENT.size() - 1);
                }
            }
            Journal.line("notifications: " + added + " already on the shade when the listener connected");
        } catch (Throwable t) {
            Journal.line("notifications: the shade could not be read at connect: " + Crash.firstLine(t));
        }
    }

    /** One line for a notification: the app's name, then what it says. */
    private static String lineOf(StatusBarNotification sbn) {
        try {
            String line = words(sbn.getNotification());
            // A running timer is often a custom layout with no title and no text at all. Dropping it is how a
            // question about a timer answered "no new notifications" with one counting down on the screen.
            if (line.isEmpty()) line = "(no words in it)";
            NotifSvc s = I;
            String pkg = sbn.getPackageName();
            // This app's own notification is not noise: when the owner asks what is on his phone, the one his own
            // agent posted is the one he may need to act on. It is listed and marked, not hidden.
            if (s != null && s.getPackageName().equals(pkg)) {
                return "Freeslide (this app, its own run notice)  " + clip(line, 120);
            }
            return label(pkg) + "  " + clip(line, 120);
        } catch (Throwable t) {
            return "";
        }
    }

    /** The app's name as a person reads it, falling back to the package when there is nothing better. */
    private static String label(String pkg) {
        try {
            String human = AppNames.human(pkg);
            return human.isEmpty() ? pkg : human;
        } catch (Throwable t) {
            return pkg;
        }
    }

    /** Everything a notification says, from every place it can keep its words. */
    private static String words(Notification n) {
        if (n == null) return "";
        StringBuilder sb = new StringBuilder();
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence sub = n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT);
        CharSequence big = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (title != null) sb.append(title.toString().trim());
        if (text != null && text.length() > 0) {
            if (sb.length() > 0) sb.append(": ");
            sb.append(text.toString().trim());
        }
        if (big != null && big.length() > 0 && !sb.toString().contains(big.toString().trim())) {
            if (sb.length() > 0) sb.append(": ");
            sb.append(big.toString().trim());
        }
        if (sub != null && sub.length() > 0 && !sb.toString().contains(sub.toString().trim())) {
            if (sb.length() > 0) sb.append(": ");
            sb.append(sub.toString().trim());
        }
        CharSequence[] lines = n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) {
            for (CharSequence l : lines) {
                if (l == null || l.length() == 0) continue;
                String t = l.toString().trim();
                if (t.isEmpty() || sb.toString().contains(t)) continue;
                if (sb.length() > 0) sb.append(": ");
                sb.append(t);
            }
        }
        if (sb.length() == 0 && n.tickerText != null) sb.append(n.tickerText.toString().trim());
        // A timer's words are often only in its layout: the shade showed "7 minutes" and a live countdown on a
        // notification whose title, text and sub-text were all empty, and the answer called it "without text".
        if (sb.length() == 0) sb.append(fromLayout(n));
        return sb.toString();
    }

    /** The text inside a notification's own layout, for the ones that keep no words in the usual fields. */
    private static String fromLayout(Notification n) {
        NotifSvc s = I;
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        try {
            collect(s, n.contentView, out);
            if (out.length() == 0) collect(s, n.bigContentView, out);
        } catch (Throwable t) {
            Journal.line("notifications: the layout could not be read: " + Crash.firstLine(t));
        }
        return out.toString();
    }

    private static void collect(Context c, android.widget.RemoteViews rv, StringBuilder out) {
        if (rv == null) return;
        try {
            android.view.View v = rv.apply(c, new android.widget.FrameLayout(c));
            walk(v, out);
        } catch (Throwable ignored) {
        }
    }

    private static void walk(android.view.View v, StringBuilder out) {
        if (v == null) return;
        if (v instanceof android.widget.TextView) {
            CharSequence t = ((android.widget.TextView) v).getText();
            if (t != null) {
                String s = t.toString().trim();
                if (!s.isEmpty() && !out.toString().contains(s)) {
                    if (out.length() > 0) out.append(": ");
                    out.append(s);
                }
            }
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), out);
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        // The app's own progress notices are not what the phone heard: a question about notifications must
        // not be answered with noise this app made itself.
        if (getPackageName().equals(sbn.getPackageName())) return;
        try {
            CharSequence title = sbn.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = sbn.getNotification().extras.getCharSequence(Notification.EXTRA_TEXT);
            String line = (title == null ? "" : title.toString().trim());
            String body = (text == null ? "" : text.toString().trim());
            if (!body.isEmpty()) line = line.isEmpty() ? body : line + ": " + body;
            if (line.isEmpty()) return;
            synchronized (RECENT) {
                RECENT.add(0, sbn.getPackageName() + "  " + clip(line, 120));
                while (RECENT.size() > 12) RECENT.remove(RECENT.size() - 1);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        String line = lineOf(sbn);
        synchronized (RECENT) {
            RECENT.remove(line);
        }
    }

    private static String clip(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "...";
    }

    public static boolean ready() {
        return I != null;
    }

    /** How many notifications the listener has seen since this process started, for the journal. */
    public static int seen() {
        synchronized (RECENT) {
            return RECENT.size();
        }
    }

    /**
     * What is on the shade right now.
     *
     * The list used to be whatever the listener had collected since it connected, so a timer that was already
     * running was invisible and a notification that had been dismissed was still in it. The question is about the
     * phone now, so the shade is read now, and the collected list is only the fallback when the service is not
     * connected.
     */
    public static List<String> live() {
        List<String> out = new ArrayList<>();
        NotifSvc s = I;
        if (s != null) {
            try {
                StatusBarNotification[] live = s.getActiveNotifications();
                if (live != null) {
                    for (StatusBarNotification sbn : live) {
                        if (sbn == null || sbn.getNotification() == null) continue;
                        // The phone's own "notifications are paused" notice is said at the top of the answer, so it is
                        // not counted again as if it were one of his notifications.
                        String words = words(sbn.getNotification()).toLowerCase(java.util.Locale.US);
                        if (words.contains("paused by do not disturb")) continue;
                        out.add(lineOf(sbn));
                    }
                }
            } catch (Throwable t) {
                Journal.line("notifications: the shade could not be read: " + Crash.firstLine(t));
            }
        }
        if (out.isEmpty()) {
            synchronized (RECENT) {
                out.addAll(RECENT);
            }
        }
        return out;
    }

    /** The newest few, for answering a question about what just arrived. */
    public static String digest(int n) {
        return answerText(n, "the chat question asked");
    }

    /**
     * Every notification on the shade right now, one per line.
     *
     * This is what the run is given when it asks. It used to return the list collected since the listener
     * connected, so the same answer came back with the timer running and after it was deleted: a reader that
     * cannot tell those apart looks like it worked.
     */
    public static String dump() {
        return answerText(50, "the run asked");
    }

    /**
     * The notification text handed to the model, for whichever path is asking.
     *
     * There are two: the chat question ("what notifications are on my phone") builds its facts in
     * MainActivity.think and calls digest(), and a run's notifications command calls dump(). A fix that landed on
     * one of them looked like it did nothing on the device, twice. Both go through here now, and the journal names
     * the caller and the count, so the next round can point at the line that wrote the answer it read.
     */
    public static String answerText(int max, String who) {
        java.util.List<String> now = live();
        if (now.size() > max) now = now.subList(0, max);
        StringBuilder sb = new StringBuilder();
        String dnd = doNotDisturb();
        if (!dnd.isEmpty()) {
            // With Do Not Disturb on, the shade hides what is there and reports only that it is paused, so a
            // confident short list would omit exactly what the owner asked about. It has to be said out loud.
            sb.append("Do Not Disturb is on (").append(dnd).append("), so the phone is hiding notifications: ")
                    .append("what follows may not be everything that arrived.").append('\n');
        }
        if (now.isEmpty()) {
            sb.append(dnd.isEmpty()
                    ? "(nothing on the shade right now)"
                    : "(nothing readable on the shade while Do Not Disturb is on)");
            return sb.toString().trim();
        }
        sb.append("the shade right now, ").append(now.size())
                .append(now.size() == 1 ? " notification, one per line:" : " notifications, one per line:").append('\n');
        for (int i = 0; i < now.size(); i++) sb.append(i + 1).append(". ").append(now.get(i)).append('\n');
        String out = sb.toString().trim();
        // The exact list the model is given, in the journal, with which path asked for it. Without it there was no
        // way to tell a reader that drops an item from an answer that drops one.
        Journal.line("notifications: " + who + ", handing the model " + now.size() + " line(s):\n" + out);
        return out;
    }

    /**
     * The system's own notice that it is holding notifications, which is what a Modes tile leaves in the shade.
     *
     * On Android 16 Do Not Disturb is a mode, and the interruption filter can read as unknown while a mode is
     * active, so the phone's own sentence is the surest signal available to a listener.
     */
    private static String pausedInShade() {
        NotifSvc s = I;
        if (s == null) return "";
        try {
            StatusBarNotification[] live = s.getActiveNotifications();
            if (live == null) return "";
            for (StatusBarNotification sbn : live) {
                if (sbn == null || sbn.getNotification() == null) continue;
                String words = words(sbn.getNotification()).toLowerCase(java.util.Locale.US);
                if (words.contains("paused by do not disturb")) return "the phone says so in the shade";
                if (words.contains("do not disturb")) return "the phone says so in the shade";
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /** Whether Do Not Disturb is on, in words, or empty when it is off. */
    public static String doNotDisturb() {
        String fromShade = pausedInShade();
        if (!fromShade.isEmpty()) return fromShade;
        NotifSvc s = I;
        if (s != null) {
            try {
                int f = s.getCurrentInterruptionFilter();
                if (f == NotificationManager.INTERRUPTION_FILTER_ALL) return "";
                if (f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
                    return f == NotificationManager.INTERRUPTION_FILTER_NONE ? "everything silenced"
                            : f == NotificationManager.INTERRUPTION_FILTER_ALARMS ? "alarms only"
                            : "priority only";
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            android.content.Context c = s == null ? null : s.getApplicationContext();
            if (c == null) return "";
            int zen = android.provider.Settings.Global.getInt(c.getContentResolver(), "zen_mode", 0);
            if (zen == 0) return "";
            return zen == 1 ? "priority only" : zen == 2 ? "everything silenced" : "alarms only";
        } catch (Throwable t) {
            return "";
        }
    }
}
