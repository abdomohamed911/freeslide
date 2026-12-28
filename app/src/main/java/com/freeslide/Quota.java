package com.freeslide;

import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * What is left of the free allowance, counted here on the phone.
 *
 * Google does not publish a per-day table for the text models on its rate limits page; it says the
 * numbers live in the AI Studio dashboard for the project. So this counts every call the app makes,
 * keeps a margin, and treats a 429 as the truth when it arrives. The one number that is published
 * and that we do know is the Live API on the free tier: 5 requests a minute, 20 a day, read from
 * https://ai.google.dev/gemini-api/docs/rate-limits.
 *
 * Nothing here spends anything: a key test never counts against a task's allowance because it is a
 * single call to the cheapest model and it is counted separately.
 */
public final class Quota {

    /** Published, free tier, for gemini-live-1 (BidiGenerateContent). */
    public static final int LIVE_PER_MINUTE = 5;
    public static final int LIVE_PER_DAY = 20;

    /**
     * A day's calls for a text model when we have no published number. Deliberately cautious: the
     * router keeps a margin under it, and a 429 teaches it the real number for the rest of the day.
     */
    private static final int TEXT_PER_DAY_DEFAULT = 100;
    /** Leave this share of the day's allowance unspent, so a long task can always finish. */
    private static final double MARGIN = 0.15;

    private Quota() {
    }

    private static SharedPreferences p() {
        return Prefs.prefs();
    }

    /** The day key, in Pacific time, because that is when Google's daily quotas reset. */
    private static String day() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("America/Los_Angeles"));
        return f.format(new Date());
    }

    private static String minute() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd-HH-mm", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("America/Los_Angeles"));
        return f.format(new Date());
    }

    public static int usedToday(String model) {
        return p().getInt("quota_" + model + "_" + day(), 0);
    }

    public static int usedThisMinute(String model) {
        return p().getInt("quota_min_" + model + "_" + minute(), 0);
    }

    public static int budget(String model) {
        if (isLive(model)) return LIVE_PER_DAY;
        return p().getInt("quota_budget_" + model, TEXT_PER_DAY_DEFAULT);
    }

    /** How many more calls this model can take today, keeping the margin back. */
    public static int left(String model) {
        int b = budget(model);
        int keep = (int) Math.ceil(b * MARGIN);
        return Math.max(0, b - keep - usedToday(model));
    }

    public static boolean hasRoom(String model) {
        if (isLive(model) && usedThisMinute(model) >= LIVE_PER_MINUTE) return false;
        return left(model) > 0;
    }

    /** Count one call, and one 429 if the service said so. */
    public static void spend(String model, boolean rateLimited) {
        try {
            SharedPreferences.Editor e = p().edit();
            e.putInt("quota_" + model + "_" + day(), usedToday(model) + 1);
            e.putInt("quota_min_" + model + "_" + minute(), usedThisMinute(model) + 1);
            if (rateLimited) {
                // A 429 is the only real number we get: take the count that hit the wall as the budget.
                int hit = usedToday(model) + 1;
                e.putInt("quota_budget_" + model, Math.max(hit, 1));
                e.putLong("quota_hit_" + model, System.currentTimeMillis());
            }
            e.apply();
        } catch (Throwable ignored) {
        }
    }

    public static void spend(String model) {
        spend(model, false);
    }

    /** The first model in the list with room left, or null when they are all spent. */
    public static String pick(List<String> chain) {
        if (chain == null) return null;
        for (String m : chain) {
            if (m != null && !m.trim().isEmpty() && hasRoom(m)) return m;
        }
        return null;
    }

    /** One plain line for when nothing has room left, instead of failing in the middle of a task. */
    public static String spentLine(List<String> chain) {
        StringBuilder sb = new StringBuilder("I have used today's free allowance for ");
        if (chain == null || chain.isEmpty()) {
            sb.append("the models this phone is set to");
        } else {
            for (int i = 0; i < chain.size(); i++) {
                if (i > 0) sb.append(i == chain.size() - 1 ? " and " : ", ");
                sb.append(chain.get(i)).append(" (").append(usedToday(chain.get(i))).append(" of ")
                        .append(budget(chain.get(i))).append(")");
            }
        }
        sb.append(". It resets at midnight Pacific time. Nothing was left half done.");
        return sb.toString();
    }

    /** A short line for Settings, so the numbers are never a mystery. */
    public static String summary() {
        StringBuilder sb = new StringBuilder();
        for (String m : Prefs.chain()) {
            sb.append(m).append(": ").append(usedToday(m)).append(" of ").append(budget(m)).append(" used today, ")
                    .append(left(m)).append(" left\n");
        }
        sb.append("gemini-live-1: ").append(usedToday("gemini-live-1")).append(" of ").append(LIVE_PER_DAY)
                .append(" sessions today (the published free limit)");
        return sb.toString();
    }

    private static boolean isLive(String model) {
        return model != null && model.startsWith("gemini-live");
    }
}
