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

    /** True when the phone is set to Arabic, so the card speaks the language he reads. */
    public static boolean arabic() {
        try {
            return "ar".equals(java.util.Locale.getDefault().getLanguage());
        } catch (Throwable t) {
            return false;
        }
    }

    /** One short line for the status chip, naming the state the service is actually in. */
    public static String explain(Context c) {
        boolean ar = arabic();
        switch (state(c)) {
            case REFUSED:
                return ar ? "المفتاح مفتوح لكن أندرويد لا يشغّل الخدمة" : "The switch is on but Android is not running it";
            case STARTING:
                return ar ? "أندرويد بدأ يشغّلها، استنى ثانية" : "Android has handed it over and it is starting";
            case OFF:
                return ar ? "التحكم في الشاشة مقفول" : "Screen control is off";
            default:
                return ar ? "التحكم في الشاشة شغّال" : "Screen control is running";
        }
    }

    /**
     * The recovery card: what happened in one sentence, then the exact steps to get it back, in the
     * phone's language. Shown only when the switch and the service disagree.
     */
    public static String recovery(Context c) {
        boolean ar = arabic();
        switch (state(c)) {
            case REFUSED:
                return ar
                        ? "المفتاح مفتوح في إعدادات أندرويد، لكن النظام مش مشغّل الخدمة: ده بيحصل لما الخدمة تقع وهي بتقوم، "
                        + "أو لما التطبيق يتحدّث والمفتاح مفتوح.\n"
                        + "١. افتح الإعدادات، إمكانية الوصول، Freeslide screen control.\n"
                        + "٢. اقفل المفتاح، استنى ٣ ثواني، وافتحه تاني.\n"
                        + "٣. لو رجع يقول malfunctioning، افتح معلومات التطبيق، من النقط التلاتة اختار Allow restricted settings، "
                        + "وبعدين ارجع للمفتاح واقفله وافتحه.\n"
                        + "٤. ارجع للتطبيق، هو بياخد باله لوحده."
                        : "The switch is on in Android, but Android is not running the service. That happens when the "
                        + "service falls over while starting, or when the app is updated while the switch is on.\n"
                        + "1. Open Settings, Accessibility, Freeslide screen control.\n"
                        + "2. Turn the switch off, wait three seconds, turn it on again.\n"
                        + "3. If it still says malfunctioning: open App info, three dots, Allow restricted settings, "
                        + "then go back and turn the switch off and on.\n"
                        + "4. Come back here. The app picks it up on its own.";
            case STARTING:
                return ar
                        ? "أندرويد بدأ يشغّل الخدمة، والتطبيق مستني. لو قعدت كده: اضغط Retry، وعلى شاومي خلّي "
                        + "Autostart مفتوح والبطارية No restrictions."
                        : "Android has handed the service over and the app is waiting for it to start. If it stays here: "
                        + "tap Retry, and on a Xiaomi set Autostart on and battery to No restrictions.";
            case OFF:
                return ar
                        ? "التحكم في الشاشة مقفول. افتحه مرة واحدة من إعدادات إمكانية الوصول، والتطبيق بياخده لوحده."
                        : "Screen control is off in Android's own list, so the app cannot see or touch the screen. Find "
                        + "\"Freeslide screen control\" in that list and turn it on; the app picks it up by itself."
                        + lastSeen();
            default:
                return ar ? "التحكم في الشاشة شغّال." : "Screen control is running.";
        }
    }

    /** When screen control was last seen on, in the owner's clock, or nothing when it never was. */
    static String lastSeen() {
        long at = Prefs.screenOnAt();
        if (at <= 0) return "";
        return " It was last on at " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                .format(new java.util.Date(at)) + ".";
    }

    /**
     * What the app cannot promise, said plainly. Android owns this switch, not the app.
     */
    public static String limits(Context c) {
        boolean ar = arabic();
        return ar
                ? "اللي التطبيق ما يقدرش يضمنه: إيقاف قسري للتطبيق، أو موفّر بطارية من الشركة بيقتله، "
                + "أو إعادة تشغيل على جهاز محتاج Autostart. في الحالات دي أندرويد بيقفل الخدمة، "
                + "والتطبيق يقدر بس يقولك ويرجّعك للمفتاح."
                : "What the app cannot promise: a force stop, a manufacturer battery saver that kills the app, or a "
                + "restart on a phone that needs Autostart. Android switches the service off in those cases, and the "
                + "app can only tell you and put the switch back in front of you.";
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
        String component = new ComponentName(c, Screen.class).flattenToString();
        Intent i = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS");
        i.putExtra(Intent.EXTRA_COMPONENT_NAME, component);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // Ask whether anything can answer it before starting it, and say why when nothing can. The catch here used
        // to swallow the reason, so the wizard landed on the accessibility list twice with nothing in the journal
        // saying why, and the only way to tell was to guess.
        try {
            if (c.getPackageManager() != null && i.resolveActivity(c.getPackageManager()) == null) {
                Journal.line("screen control: nothing answers the detail page for " + component
                        + ", so the accessibility list is opened instead");
                openScreen(c);
                return;
            }
            c.startActivity(i);
            Journal.line("screen control: opened the detail page for " + component);
        } catch (Throwable t) {
            Journal.line("screen control: the detail page for " + component + " did not open ("
                    + Crash.firstLine(t) + "), so the accessibility list is opened instead");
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
