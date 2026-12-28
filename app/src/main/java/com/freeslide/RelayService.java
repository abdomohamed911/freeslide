package com.freeslide;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Keeps the phone reachable through the relay while the app is in the background. */
public class RelayService extends Service {

    private static final String CHANNEL = "relay";
    private static final int ID = 43;

    @Override
    public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Relay", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // startForeground throws when Android will not let a background start, and an exception
        // here kills the whole process, the screen reader included. Report it and give up quietly.
        try {
            Notification n = build();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(ID, n);
            }
        } catch (Throwable t) {
            Journal.line("relay could not run in the background: " + t.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }
        Relay.start(this);
        return START_STICKY;
    }

    private Notification build() {
        PendingIntent open = PendingIntent.getActivity(this, 21,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Freeslide is reachable")
                .setContentText(Prefs.relayUrl().replace("https://", ""))
                .setOngoing(true)
                .setContentIntent(open)
                .build();
    }

    @Override
    public void onDestroy() {
        Relay.stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
