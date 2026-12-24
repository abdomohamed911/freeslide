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

/** Keeps the local control API alive while the screen is off or another app is in front. */
public class ApiService extends Service {

    private static final String CHANNEL = "api";
    private static final int ID = 42;

    @Override
    public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Control API", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID, n);
        }
        HttpApi.start(this);
        return START_STICKY;
    }

    private Notification build() {
        PendingIntent open = PendingIntent.getActivity(this, 11,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Freeslide control API")
                .setContentText("listening on port " + Prefs.apiPort() + (Prefs.apiLan() ? ", whole network" : ", this phone only"))
                .setOngoing(true)
                .setContentIntent(open);
        return b.build();
    }

    @Override
    public void onDestroy() {
        HttpApi.stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
