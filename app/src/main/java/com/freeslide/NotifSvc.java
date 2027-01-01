package com.freeslide;

import android.app.Notification;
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
        return sb.toString();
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
        java.util.List<String> now = live();
        if (now.isEmpty()) return "(nothing on the shade right now)";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < now.size() && i < n; i++) sb.append(now.get(i)).append('\n');
        return sb.toString().trim();
    }

    /**
     * Every notification on the shade right now, one per line.
     *
     * This is what the run is given when it asks. It used to return the list collected since the listener
     * connected, so the same answer came back with the timer running and after it was deleted: a reader that
     * cannot tell those apart looks like it worked.
     */
    public static String dump() {
        java.util.List<String> now = live();
        if (now.isEmpty()) return "(nothing on the shade right now)";
        StringBuilder sb = new StringBuilder();
        sb.append("the shade right now, ").append(now.size())
                .append(now.size() == 1 ? " notification:" : " notifications:").append('\n');
        for (String s : now) sb.append("- ").append(s).append('\n');
        return sb.toString().trim();
    }
}
