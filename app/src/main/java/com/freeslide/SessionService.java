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
        start(c, goal, "");
    }

    public static void start(Context c, String goal, String plan) {
        Intent i = new Intent(c, SessionService.class).setAction(ACTION_START)
                .putExtra(EXTRA_GOAL, goal).putExtra("plan", plan == null ? "" : plan);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    public static void stop(Context c) {
        c.startService(new Intent(c, SessionService.class).setAction(ACTION_STOP));
    }

    public static void stopFromOverlay(Context c) {
        Runner.stop();
    }

    public static void resume(Context c) {
        c.startService(new Intent(c, SessionService.class).setAction(ACTION_RESUME));
    }

    public static void finished() {
        SessionService s = instance;
        if (s != null) s.stopSelf();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        app = getApplicationContext();
        Prefs.init(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            // Low, silent and collapsed: a status line in the shade, never a card over the screen.
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Task run", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Shows while Freeslide is acting on this phone");
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.enableLights(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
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
        if (ACTION_STOP.equals(action)) {
            Runner.stop();
            stopSelf();
            return START_NOT_STICKY;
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
            goForeground();
            final String g = goal.trim();
            final String pl = plan == null ? "" : plan;
            worker = new Thread(new Runner(g, pl), "run");
            worker.start();
            return START_STICKY;
        }
        goForeground();
        return START_STICKY;
    }

    private void goForeground() {
        Notification n = build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID, n);
        }
    }

    private Notification build() {
        PendingIntent open = PendingIntent.getActivity(this, 1,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2,
                new Intent(this, SessionService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent resume = PendingIntent.getService(this, 3,
                new Intent(this, SessionService.class).setAction(ACTION_RESUME),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        String title = Journal.step > 0 ? "Freeslide, step " + Journal.step : "Freeslide";
        android.app.RemoteInput ri = new android.app.RemoteInput.Builder(SayReceiver.KEY)
                .setLabel("Tell it something")
                .build();
        PendingIntent say = PendingIntent.getBroadcast(this, 4,
                new Intent(this, SayReceiver.class).setAction("say"),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(clip(title, 40))
                .setContentText(clip(Journal.status, 60))
                .setSubText(Journal.plan == null || Journal.plan.isEmpty() ? null : clip(Journal.plan, 40))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setDefaults(0)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setLocalOnly(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Stop", stop).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Reply", say)
                        .addRemoteInput(ri)
                        .setAllowGeneratedReplies(false)
                        .build());
        if (Journal.state == Journal.State.PAUSED) {
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Resume", resume).build());
        }
        return b.build();
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').trim();
        return t.length() <= n ? t : t.substring(0, n - 1) + "\u2026";
    }

    private long lastNotify = 0;

    /** Keeps the notification showing the current step while it works, not only when it pauses. */
    private void updateNotification() {
        long now = System.currentTimeMillis();
        if (now - lastNotify < 1200) return;
        lastNotify = now;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && Journal.state != Journal.State.IDLE) nm.notify(ID, build());
    }

    /** Swiping the app away must not end a task that is in the middle of doing something. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Journal.line("the app was swiped away, the task keeps going");
        super.onTaskRemoved(rootIntent);
    }
}
