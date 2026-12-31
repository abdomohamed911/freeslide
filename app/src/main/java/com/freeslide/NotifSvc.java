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
                if (sbn == null || getPackageName().equals(sbn.getPackageName())) continue;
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
            CharSequence title = sbn.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = sbn.getNotification().extras.getCharSequence(Notification.EXTRA_TEXT);
            String line = (title == null ? "" : title.toString().trim());
            String body = (text == null ? "" : text.toString().trim());
            if (!body.isEmpty()) line = line.isEmpty() ? body : line + ": " + body;
            return line.isEmpty() ? "" : sbn.getPackageName() + "  " + clip(line, 120);
        } catch (Throwable t) {
            return "";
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

    /** The newest few, for answering a question about what just arrived. */
    public static String digest(int n) {
        synchronized (RECENT) {
            if (RECENT.isEmpty()) return "(nothing yet)";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < RECENT.size() && i < n; i++) sb.append(RECENT.get(i)).append('\n');
            return sb.toString().trim();
        }
    }

    public static String dump() {
        synchronized (RECENT) {
            if (RECENT.isEmpty()) return "(no notifications read yet)";
            StringBuilder sb = new StringBuilder();
            for (String s : RECENT) sb.append(s).append('\n');
            return sb.toString();
        }
    }
}
