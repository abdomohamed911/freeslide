package com.freeslide;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The names people actually say for the apps they mean.
 *
 * The idea comes from My Dive (dreamstation1/mydive, Apache 2.0), rewritten here: its table is Korean,
 * ours is Egyptian Arabic and English. Saying "الواتس" or "وتساب" should open WhatsApp without the
 * model having to translate it first, and it feeds the app-matching rule, which still refuses to guess
 * when a name fits more than one app.
 */
public final class Aliases {

    /** One row per app: every name that means it, in the flattened form matching uses. */
    private static final Map<String, List<String>> TABLE = new LinkedHashMap<>();

    private static void row(String... names) {
        List<String> flat = new ArrayList<>();
        for (String n : names) {
            String f = n.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
            if (!f.isEmpty()) flat.add(f);
        }
        if (flat.isEmpty()) return;
        for (String n : flat) {
            List<String> all = new ArrayList<>(flat);
            TABLE.put(n, all);
        }
    }

    static {
        row("واتساب", "واتس", "وتساب", "whatsapp", "whatsappbusiness");
        row("تلجرام", "تليجرام", "تليقرام", "telegram");
        row("يوتيوب", "youtube", "youtubemusic", "يوتيوبموسيقى");
        row("انستا", "انستجرام", "انستقرام", "instagram");
        row("فيسبوك", "فيس", "facebook");
        row("تويتر", "اكس", "twitter", "x");
        row("تيكتوك", "تيكتوك", "tiktok");
        row("سناب", "سنابشات", "snapchat");
        row("خرايط", "خرائط", "جوجلماب", "maps", "googlemaps");
        row("جيميل", "gmail");
        row("كروم", "chrome");
        row("الاعدادات", "اعدادات", "ضبط", "settings");
        row("كاميرا", "camera");
        row("صور", "معرض", "الصور", "gallery", "photos");
        row("رسايل", "الرسايل", "messages", "sms");
        row("تليفون", "phone", "dialer", "الاتصال");
        row("حاسبه", "حاسبة", "calculator");
        row("ملفات", "الملفات", "files", "myfiles");
        row("ساعه", "ساعة", "clock", "alarm", "المنبه");
        row("تقويم", "calendar");
        row("نتفليكس", "netflix");
        row("سبوتيفاي", "spotify");
        row("جوجل", "google");
    }

    private Aliases() {
    }

    /**
     * Every name that could mean what was said, the said name first. A name that is not in the table
     * comes back alone, which is what it should do: an unknown name is looked up as given.
     */
    public static List<String> namesFor(String said) {
        List<String> out = new ArrayList<>();
        if (said == null) return out;
        String f = said.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
        if (f.isEmpty()) return out;
        out.add(f);
        List<String> known = TABLE.get(f);
        // Arabic puts "ال" in front of a name when it is definite: "الواتس" is "واتس".
        if (known == null && f.length() > 2 && f.startsWith("\u0627\u0644")) known = TABLE.get(f.substring(2));
        if (known != null) for (String k : known) if (!out.contains(k)) out.add(k);
        return out;
    }

    /** The English name of a known app, for a message that has to read like a sentence. */
    public static String canonical(String said) {
        List<String> names = namesFor(said);
        if (names.size() <= 1) return said == null ? "" : said.trim();
        for (String n : names) {
            boolean latin = true;
            for (int i = 0; i < n.length(); i++) {
                char c = n.charAt(i);
                if (c > 127) {
                    latin = false;
                    break;
                }
            }
            if (latin) return n;
        }
        return names.get(names.size() - 1);
    }
}
