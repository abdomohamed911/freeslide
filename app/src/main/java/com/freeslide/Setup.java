package com.freeslide;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;

/** Reads and opens the four things the phone has to allow. */
public final class Setup {

    /** True when Android itself hands this service to the app as enabled. */
    public static boolean listedByAndroid(Context c) {
        String me = c.getPackageName() + "/" + Screen.class.getName();
        try {
            AccessibilityManager am = (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am != null) {
                for (AccessibilityServiceInfo info : am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                    if (info != null && me.equals(info.getId())) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** True when the system's own setting says the service is switched on, whatever Android does with it. */
    public static boolean settingSaysOn(Context c) {
        String me = c.getPackageName() + "/" + Screen.class.getName();
        try {
            String v = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (v == null) return false;
            return v.contains(me) || v.contains(c.getPackageName() + "/.Screen");
        } catch (Throwable t) {
            return false;
        }
    }

    /** The switch reads as on, whether or not Android is actually running the service. */
    public static boolean screenOn(Context c) {
        return listedByAndroid(c) || settingSaysOn(c);
    }

    /** Off, switched on but refused by the system, switched on and starting, or running. */
    public static final int OFF = 0;
    public static final int REFUSED = 1;
    public static final int STARTING = 2;
    public static final int LIVE = 3;

    public static int state(Context c) {
        if (connected()) return LIVE;
        if (listedByAndroid(c)) return STARTING;
        if (settingSaysOn(c)) return REFUSED;
        return OFF;
    }

    /** One short line for the card, naming the state he is actually in. */
    public static String explain(Context c) {
        switch (state(c)) {
            case REFUSED:
                return "The switch is on in Android but Android is not running it. Turn it off, wait three seconds, turn it on. If it still says the service is malfunctioning, the last error line below is the crash.";
            case STARTING:
                return "Android has handed it over and the app is waiting for it to start. Tap Retry. If it stays here on a Xiaomi, set Autostart on and battery to No restrictions.";
            case OFF:
                return "Screen control is off. Turn it on once and come back; the app picks it up by itself.";
            default:
                return "Screen control is running.";
        }
    }

    /** What Android reports, for a screenshot when it will not connect. */
    public static String diagnostic(Context c) {
        return "Android lists it: " + (listedByAndroid(c) ? "yes" : "no")
                + " · switch: " + (settingSaysOn(c) ? "on" : "off")
                + " · running: " + (connected() ? "yes" : "no")
                + " · " + android.os.Build.MANUFACTURER + " " + android.os.Build.VERSION.RELEASE;
    }

    /** True when the service is not only switched on but running in this app right now. */
    public static boolean connected() {
        return Screen.I != null;
    }

    /** Android can hand the service over a second or two after the toggle; wait instead of failing. */
    public static boolean waitForScreen(Context c, int ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (connected()) return true;
            if (!screenOn(c)) return false;
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                return connected();
            }
        }
        return connected();
    }

    /** The page that has this service's own toggle, not the long list. */
    public static void openScreenDetail(Context c) {
        try {
            Intent i = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS");
            i.putExtra(Intent.EXTRA_COMPONENT_NAME, new ComponentName(c, Screen.class).flattenToString());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            openScreen(c);
        }
    }

    public static boolean notificationsOn(Context c) {
        try {
            String v = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            return v != null && v.contains(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean batteryFree(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    public static void openScreen(Context c) {
        go(c, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    public static void openNotifications(Context c) {
        go(c, new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
    }

    public static void askBattery(Context c) {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + c.getPackageName()));
            c.startActivity(i);
        } catch (Throwable t) {
            go(c, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    public static void openAppInfo(Context c) {
        go(c, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName())));
    }

    private static void go(Context c, Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            Journal.line("could not open that settings page");
        }
    }
}
