package com.freeslide;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * One table of the things that go wrong, so the same failure always says the same thing and always
 * carries the same code. The code is what he can quote; the cause and the fix are what he can act on.
 *
 * Nothing here ever carries the key, the screen's text or anything he typed.
 */
public final class Errors {

    public static final class Info {
        public final String code;
        /** What happened, in plain words. */
        public final String cause;
        /** The one thing to do about it. */
        public final String fix;
        /** Whether trying the same thing again can work. */
        public final boolean retryable;

        Info(String code, String cause, String fix, boolean retryable) {
            this.code = code;
            this.cause = cause;
            this.fix = fix;
            this.retryable = retryable;
        }
    }

    public static final Info ACCESSIBILITY_OFF = new Info("FS-01",
            "Freeslide screen control is switched off, so it cannot see or touch the phone.",
            "Settings, Accessibility, Freeslide screen control, turn it on.", true);
    public static final Info ACCESSIBILITY_NOT_CONNECTED = new Info("FS-02",
            "The switch is on but Android is not running the service.",
            "Turn the switch off, wait three seconds, turn it on again.", true);
    public static final Info MIC_DENIED = new Info("FS-03",
            "The microphone permission was refused, so there is nothing to listen to.",
            "Settings, Apps, Freeslide, Permissions, Microphone, Allow.", true);
    public static final Info MIC_BUSY = new Info("FS-04",
            "Another app is using the microphone.",
            "Close the other call or recorder, then try again.", true);
    public static final Info SCREEN_SHARE_DECLINED = new Info("FS-05",
            "Screen sharing was declined, so the call cannot see the phone.",
            "Start the call again and allow screen sharing.", true);
    public static final Info PROJECTION_LOST = new Info("FS-06",
            "Screen sharing stopped, usually because the phone locked or the share was ended.",
            "Start the call again and keep the screen on.", true);
    public static final Info NO_KEY = new Info("FS-07",
            "There is no model key saved on this phone.",
            "Settings, paste your Gemini key, Save.", true);
    public static final Info UNAUTHORISED = new Info("FS-08",
            "The model refused the key: it is wrong, deleted or for another service.",
            "Make a new key in AI Studio and paste it into Settings.", true);
    public static final Info RATE_LIMITED = new Info("FS-09",
            "The model is rate limited right now.",
            "Wait a minute and try again.", true);
    public static final Info SERVER_ERROR = new Info("FS-10",
            "The model service had a server error.",
            "Try again in a moment.", true);
    public static final Info NO_NETWORK = new Info("FS-11",
            "The phone has no usable connection.",
            "Check mobile data or Wi-Fi, then try again.", true);
    public static final Info REALTIME_FAILED = new Info("FS-12",
            "The voice connection could not be opened.",
            "Try again. If it keeps failing, switch the voice engine to Gemini in Settings.", true);
    public static final Info ICE_TIMEOUT = new Info("FS-13",
            "The voice connection never got through, which is usually a strict network.",
            "Try again on Wi-Fi, or switch the voice engine to Gemini.", true);
    public static final Info AUDIO_ROUTE_LOST = new Info("FS-14",
            "The speaker or microphone was taken by something else.",
            "Unplug or close the other audio app, then start the call again.", true);
    public static final Info FALLBACK_EXHAUSTED = new Info("FS-15",
            "Every engine it could try has failed.",
            "Check the key and the connection, then try once more.", false);
    public static final Info STEP_BUDGET = new Info("FS-16",
            "It used the steps a task is allowed without finishing.",
            "Say what you want in smaller pieces, or raise the step limit in Settings.", false);
    public static final Info NOTHING_CHANGING = new Info("FS-17",
            "It pressed things and the screen did not change, so it stopped instead of guessing.",
            "Tell it what the screen looks like now, or do that step yourself.", true);
    public static final Info APPROVAL_TIMEOUT = new Info("FS-18",
            "It asked for your yes and did not get an answer in time, so it stopped.",
            "Say it again and answer the card when it appears.", true);
    public static final Info DURATION_CAP = new Info("FS-19",
            "The call reached the time limit.",
            "Start a new call to carry on.", false);
    public static final Info INTERNAL = new Info("FS-20",
            "Something inside the app failed.",
            "Copy the details and send them on; the log has the rest.", true);

    private Errors() {
    }

    /** Which code a failure is, from what was happening and what was said. */
    public static String codeFor(SessionMachine.State from, SessionMachine.Event e, String reason) {
        String r = reason == null ? "" : reason.toLowerCase();
        if (r.contains("microphone") && (r.contains("denied") || r.contains("refused") || r.contains("permission")))
            return MIC_DENIED.code;
        if (r.contains("microphone") || r.contains("audio")) return MIC_BUSY.code;
        if (r.contains("401") || r.contains("unauthor") || r.contains("api key") || r.contains("key not valid"))
            return UNAUTHORISED.code;
        if (r.contains("429") || r.contains("rate") || r.contains("quota")) return RATE_LIMITED.code;
        if (r.contains("500") || r.contains("502") || r.contains("503") || r.contains("server")) return SERVER_ERROR.code;
        if (r.contains("network") || r.contains("unreachable") || r.contains("offline")) return NO_NETWORK.code;
        if (r.contains("timeout") || r.contains("timed out")) return ICE_TIMEOUT.code;
        if (r.contains("projection") || r.contains("screen share")) return PROJECTION_LOST.code;
        if (r.contains("approval") || r.contains("denied by the owner")) return APPROVAL_TIMEOUT.code;
        if (r.contains("no key") || r.contains("key saved")) return NO_KEY.code;
        if (from == SessionMachine.State.CONNECTING) return REALTIME_FAILED.code;
        return INTERNAL.code;
    }

    public static Info byCode(String code) {
        if (code == null) return INTERNAL;
        switch (code) {
            case "FS-01": return ACCESSIBILITY_OFF;
            case "FS-02": return ACCESSIBILITY_NOT_CONNECTED;
            case "FS-03": return MIC_DENIED;
            case "FS-04": return MIC_BUSY;
            case "FS-05": return SCREEN_SHARE_DECLINED;
            case "FS-06": return PROJECTION_LOST;
            case "FS-07": return NO_KEY;
            case "FS-08": return UNAUTHORISED;
            case "FS-09": return RATE_LIMITED;
            case "FS-10": return SERVER_ERROR;
            case "FS-11": return NO_NETWORK;
            case "FS-12": return REALTIME_FAILED;
            case "FS-13": return ICE_TIMEOUT;
            case "FS-14": return AUDIO_ROUTE_LOST;
            case "FS-15": return FALLBACK_EXHAUSTED;
            case "FS-16": return STEP_BUDGET;
            case "FS-17": return NOTHING_CHANGING;
            case "FS-18": return APPROVAL_TIMEOUT;
            case "FS-19": return DURATION_CAP;
            default: return INTERNAL;
        }
    }

    /**
     * The text behind "Copy details": enough to diagnose it, and nothing private. No key, no screen
     * text, no chat.
     */
    public static String report(Context c, SessionMachine.Snapshot s) {
        StringBuilder sb = new StringBuilder();
        String code = s == null ? INTERNAL.code : s.code;
        Info info = byCode(code);
        sb.append("Freeslide ").append(version(c)).append('\n');
        sb.append("code: ").append(info.code).append('\n');
        sb.append("what: ").append(s == null ? "" : s.reason).append('\n');
        sb.append("cause: ").append(info.cause).append('\n');
        sb.append("fix: ").append(info.fix).append('\n');
        sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("provider: ").append(Prefs.providerLabel()).append('\n');
        sb.append("model: ").append(Prefs.model()).append('\n');
        sb.append("permissions: accessibility=").append(Setup.screenOn(c) ? "on" : "off")
                .append(", microphone=").append(micGranted(c) ? "granted" : "not granted")
                .append(", key=").append(Prefs.hasKey() ? "saved" : "missing").append('\n');
        sb.append("last lines:\n");
        for (String l : Journal.tail(40)) sb.append("  ").append(l).append('\n');
        return sb.toString();
    }

    private static boolean micGranted(Context c) {
        try {
            return c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }
}
