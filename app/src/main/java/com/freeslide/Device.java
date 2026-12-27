package com.freeslide;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** What this phone already knows about itself, so it is answered here instead of searched for. */
public final class Device {

    public static String facts(Context c) {
        StringBuilder sb = new StringBuilder();
        try {
            SimpleDateFormat f = new SimpleDateFormat("EEEE d MMMM yyyy, HH:mm:ss", Locale.US);
            sb.append("now on the phone: ").append(f.format(new Date())).append('\n');
            TimeZone tz = TimeZone.getDefault();
            int off = tz.getOffset(System.currentTimeMillis()) / 60000;
            sb.append("timezone: ").append(tz.getID()).append(" (UTC")
                    .append(off >= 0 ? "+" : "-")
                    .append(String.format(Locale.US, "%02d:%02d", Math.abs(off) / 60, Math.abs(off) % 60))
                    .append(")\n");
            sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                    .append(", Android ").append(Build.VERSION.RELEASE)
                    .append(" (sdk ").append(Build.VERSION.SDK_INT).append(")\n");
            if (c != null) {
                Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (b != null) {
                    int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL;
                    sb.append("battery: ").append(level).append('%').append(charging ? ", charging" : "").append('\n');
                }
                try {
                    StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
                    long free = fs.getAvailableBytes() / (1024L * 1024L * 1024L);
                    long total = fs.getTotalBytes() / (1024L * 1024L * 1024L);
                    sb.append("storage: ").append(free).append(" GB free of ").append(total).append(" GB\n");
                } catch (Throwable ignored) {
                }
                try {
                    ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
                    NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
                    String net = "offline";
                    if (nc != null) {
                        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) net = "wifi";
                        else if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) net = "mobile data";
                        else if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) net = "ethernet";
                        else net = "connected";
                    }
                    sb.append("network: ").append(net).append('\n');
                } catch (Throwable ignored) {
                }
                Screen s = Screen.I;
                sb.append("screen control: ").append(s == null ? "not connected" : "connected").append('\n');
            }
        } catch (Throwable t) {
            sb.append("device facts unavailable: ").append(t.getClass().getSimpleName()).append('\n');
        }
        return sb.toString().trim();
    }
}
