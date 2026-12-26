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

    /** True when Android itself lists this service as switched on. */
    public static boolean screenOn(Context c) {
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
        try {
            String v = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (v == null) return false;
            return v.contains(me) || v.contains(c.getPackageName() + "/.Screen");
        } catch (Throwable t) {
            return false;
        }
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
