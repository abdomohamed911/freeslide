package com.freeslide;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.graphics.drawable.Icon;
import android.os.IBinder;

/** Keeps a run alive while the owner is in other apps, and gives them Stop and Resume. */
public class SessionService extends Service {

    private static final String CHANNEL = "run2";
    private static final int ID = 41;

    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";
    public static final String ACTION_RESUME = "resume";
    public static final String ACTION_PAUSE = "pause";
    /** The card's own answers, reachable from the shade, so a card that cannot be tapped still has a way out. */
    public static final String ACTION_ALLOW = "allow";
    public static final String ACTION_DENY = "deny";
    public static final String EXTRA_GOAL = "goal";

    private static volatile SessionService instance;
    private static volatile Context app;

    private Thread worker;
    private final Runnable listener = this::updateNotification;

    public static Context ctx() {
        return app;
    }

    public static boolean overlayReady() {
        return instance != null;
    }

    public static void start(Context c, String goal) {
        start(c, goal, "", Chats.openId());
    }

    public static void start(Context c, String goal, String plan) {
        start(c, goal, plan, Chats.openId());
    }

    public static void start(Context c, String goal, String plan, String chatId) {
        Intent i = new Intent(c, SessionService.class).setAction(ACTION_START)
                .putExtra(EXTRA_GOAL, goal).putExtra("plan", plan == null ? "" : plan)
                .putExtra("chat", chatId == null ? "" : chatId);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    public static void stop(Context c) {
        c.startService(new Intent(c, SessionService.class).setAction(ACTION_STOP));
    }

    /**
     * The bar's stop button. It used to stop a running task only, so with voice on and no task going
     * it did nothing at all: the owner pressed STOP and the bar stayed where it was. It now stops the
     * voice session and the task, and takes the bar away, whatever state the session is in.
     */
    public static void stopFromOverlay(Context c) {
        try {
            Live.stop();
        } catch (Throwable t) {
            Journal.line("stop: voice stop threw " + Crash.firstLine(t));
        }
        Runner.stop();
        Overlay.hide();
        // And the call screen goes, so the next press of Live has a button to land on.
        SessionActivity.dismiss();
        Journal.line("stop: pressed, voice and task stopped, bar hidden, call screen closed");
    }

    public static void resume(Context c) {
        c.startService(new Intent(c, SessionService.class).setAction(ACTION_RESUME));
    }

    public static void finished() {
        SessionService s = instance;
        if (s != null) {
            s.keepFinalNotice();
            s.stopSelf();
        }
    }

    /**
     * Leaves one notice in the shade when a run ends.
     *
     * The progress notice is a foreground one and goes with the service, so a question asked after a run found no
     * Freeslide notification at all: the one thing the owner might want to act on was the one thing that was gone.
     * This one stays until he dismisses or opens it.
     */
    private void keepFinalNotice() {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;
            // One label for every surface: the notice in the shade says what the run's own state says.
            String line = AgentState.surface(Journal.agent,
                    Journal.status == null || Journal.status.trim().isEmpty() ? "the task ended" : Journal.status);
            PendingIntent open = PendingIntent.getActivity(this, 1,
                    new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle("Freeslide")
                    .setContentText(line.length() > 120 ? line.substring(0, 120) + "..." : line)
                    .setStyle(new Notification.BigTextStyle().bigText(line))
                    .setOngoing(false)
                    .setAutoCancel(true)
                    .setContentIntent(open)
                    .build();
            nm.notify(ID + 1, n);
            Journal.line("notifications: the finished notice stays in the shade until he dismisses it");
        } catch (Throwable t) {
            Journal.line("notifications: the finished notice could not be posted: " + Crash.firstLine(t));
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        app = getApplicationContext();
        Prefs.init(this);
        Chats.init(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            // Low and silent: a status line in the shade, never a card over the screen.
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Task run", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Shows while Freeslide is acting on this phone");
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        }
        Journal.addListener(listener);
    }

    @Override
    public void onDestroy() {
        Journal.removeListener(listener);
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? "" : String.valueOf(intent.getAction());
        if (ACTION_ALLOW.equals(action) || ACTION_DENY.equals(action)) {
            boolean yes = ACTION_ALLOW.equals(action);
            Journal.line("ask: " + (yes ? "allow once" : "deny") + " came from the notification");
            com.freeslide.Overlay.answerAsk(yes);
            return START_STICKY;
        }
        if (ACTION_STOP.equals(action)) {
            Runner.stop();
            // Whatever the service thinks, the owner's stop ends the run and leaves no note for recovery to
            // bring back: a stop is a decision, not an interruption.
            try {
                com.freeslide.CheckpointStore.clear();
            } catch (Throwable ignored) {
            }
            if (!Runner.running) {
                Journal.setState(Journal.State.STOPPED, "stopped by the owner");
                Journal.line("stop: the service was asked to stop with no run behind it, so the state is stopped");
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_PAUSE.equals(action)) {
            goForeground();
            Runner.requestPause();
            updateNotification();
            return START_STICKY;
        }
        if (ACTION_RESUME.equals(action)) {
            goForeground();
            Runner.resume();
            return START_STICKY;
        }
        if (ACTION_START.equals(action)) {
            String goal = intent.getStringExtra(EXTRA_GOAL);
            if (goal == null) goal = "";
            String plan = intent.getStringExtra("plan");
            String chat = intent.getStringExtra("chat");
            goForeground();
            final String g = goal.trim();
            final String pl = plan == null ? "" : plan;
            final String ch = chat == null || chat.isEmpty() ? Chats.openId() : chat;
            // The note goes down here, before the worker exists, so a run killed in its first second still
            // leaves the goal on the disk. It is written again once the run knows its task id.
            try {
                com.freeslide.CheckpointStore.write(new Checkpoint.Saved(Checkpoint.VERSION, ch, g, "", "", "",
                        "", 0, System.currentTimeMillis()));
                Journal.line("checkpoint: the note went down when the run was asked for");
            } catch (Throwable t) {
                Journal.line("checkpoint: the note could not be written at the start: " + Crash.firstLine(t));
            }
            worker = new Thread(new Runner(ch, g, pl), "run");
            worker.start();
            return START_STICKY;
        }
        goForeground();
        return START_STICKY;
    }

    /**
     * 1 = the rich one with the Reply field, 2 = title, text and Stop, 3 = plain.
     * The foreground post always uses 2, the shape that already ran on this phone; the Reply field is
     * added afterwards with a normal notify, so a rejected rich layout can never kill the service.
     */
    private static volatile int level = 0;

    private void goForeground() {
        try {
            post(build(2));
            if (level == 0 || level == 3) level = 2;
        } catch (Throwable t) {
            Journal.line("notification refused: " + t.getClass().getSimpleName());
            try {
                post(buildPlain());
                level = 3;
            } catch (Throwable again) {
                Journal.line("plain notification refused too: " + again.getClass().getSimpleName());
                return;
            }
        }
        if (level == 2) upgrade();
    }

    /** Adds the Reply field to the shade. Best effort: the service is already running by now. */
    private void upgrade() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        try {
            nm.notify(ID, build(1));
            level = 1;
        } catch (Throwable t) {
            Journal.line("reply in the notification refused: " + t.getClass().getSimpleName());
        }
    }

    private void post(Notification n) {
        if (Build.VERSION.SDK_INT >= 34) {
            // While a call is up the service is also holding the microphone, and it says so: a
            // foreground service that records audio without the type is killed on Android 14.
            int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
            if (Live.active) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            startForeground(ID, n, type);
        } else {
            startForeground(ID, n);
        }
    }

    private Notification build(int l) {
        try {
            return buildRich(l);
        } catch (Throwable t) {
            Journal.line("notification build failed: " + t.getClass().getSimpleName());
            return buildPlain();
        }
    }

    /** The plainest notification a foreground service can post. Nothing here can be rejected. */
    private Notification buildPlain() {
        PendingIntent open = PendingIntent.getActivity(this, 1,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Freeslide")
                .setContentText(AgentState.label(Journal.agent))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .build();
    }

    private Notification buildRich(int l) {
        PendingIntent open = PendingIntent.getActivity(this, 1,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2,
                new Intent(this, SessionService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent resume = PendingIntent.getService(this, 3,
                new Intent(this, SessionService.class).setAction(ACTION_RESUME),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        String title = "Freeslide, " + AgentState.label(Journal.agent)
                + (Journal.step > 0 ? ", step " + Journal.step : "");
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(clip(title, 40))
                .setContentText(clip(Journal.status, 60))
                .setStyle(new Notification.BigTextStyle().bigText(Journal.status == null ? "" : Journal.status))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(open);
        // Stop is offered at every level. With screen control off the overlay bar and its STOP are gone, so the notice
        // is the only thing left that can end a run, and a card waiting for an answer must never be unanswerable.
        b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Stop", stop).build());
        if (l <= 2 && Journal.state == Journal.State.PAUSED) {
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Resume", resume).build());
        } else if (l <= 2) {
            // Pause without ending: the run waits at the next step and carries on from there.
            PendingIntent pause = PendingIntent.getService(this, 5,
                    new Intent(this, SessionService.class).setAction(ACTION_PAUSE),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Pause", pause).build());
        }
        if (com.freeslide.Overlay.asking()) {
            // The overlay card is an accessibility window and a tap injected by another service may not reach it.
            // The shade is an ordinary notification, and its buttons are answered by the app itself.
            PendingIntent allow = PendingIntent.getService(this, 6,
                    new Intent(this, SessionService.class).setAction(ACTION_ALLOW),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            PendingIntent deny = PendingIntent.getService(this, 7,
                    new Intent(this, SessionService.class).setAction(ACTION_DENY),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Allow once", allow).build());
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Deny", deny).build());
        }
        if (l == 1) {
            PendingIntent say = PendingIntent.getBroadcast(this, 4,
                    new Intent(this, SayReceiver.class).setAction("say"),
                    PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            android.app.RemoteInput ri = new android.app.RemoteInput.Builder(SayReceiver.KEY)
                    .setLabel("Tell it something")
                    .build();
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Reply", say)
                    .addRemoteInput(ri)
                    .setAllowGeneratedReplies(false)
                    .build());
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Stop", stop).build());
        }
        return b.build();
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').trim();
        return t.length() <= n ? t : t.substring(0, n - 1) + "\u2026";
    }

    /** Rebuild the notice now, so a card that just went up shows its Allow once and Deny in the shade at once. */
    public static void refreshNotice() {
        SessionService s = instance;
        if (s == null) return;
        s.lastNotify = 0;
        try {
            s.updateNotification();
        } catch (Throwable ignored) {
        }
    }

    private long lastNotify = 0;

    /** Keeps the notification showing the current step while it works, not only when it pauses. */
    private void updateNotification() {
        long now = System.currentTimeMillis();
        if (now - lastNotify < 1200) return;
        lastNotify = now;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null || Journal.state == Journal.State.IDLE) return;
        try {
            nm.notify(ID, build(level == 0 ? 2 : level));
        } catch (Throwable t) {
            // Drop back to the shape that worked and try once more.
            level = 2;
            try {
                nm.notify(ID, build(2));
            } catch (Throwable ignored) {
            }
        }
    }

    /** Swiping the app away must not end a task that is in the middle of doing something. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Journal.line("the app was swiped away, the task keeps going");
        super.onTaskRemoved(rootIntent);
    }
}
