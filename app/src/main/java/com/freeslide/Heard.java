package com.freeslide;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * What to make of words the microphone heard.
 *
 * The idea comes from My Dive (dreamstation1/mydive, Apache 2.0), rewritten here with our own names
 * and our own words: the phone also hears us talking, and the owner should be able to say stop without
 * going through the model. Three questions, answered the same way every time:
 *
 *  - is this a stop? ("توقف", "خلاص", "stop")
 *  - is this meant for us at all, or for someone else in the room? ("يا فري سلايد ...", "... لو سمحت")
 *  - is this just our own voice, heard back through the speaker?
 *
 * The words are Egyptian Arabic as people actually speak it, and English. No other language is in the
 * lists: a word that is not here falls through to the model, which is where it belongs.
 */
public final class Heard {

    /** Said alone, these end the session. Stored flattened, because that is what is compared. */
    private static final List<String> STOP = Arrays.asList(
            "توقف", "وقف", "وقفي", "اسكت", "اسكتي", "خلاص", "بس", "كفايه", "كفاية", "بطل", "بلاش",
            "الغيه", "الغى", "الغاء", "الغي", "استنى", "استناني", "مفيش داعي", "مش عايز",
            "stop", "cancel", "wait", "quiet", "enough", "abort");

    /** Said at the start, they mean the words are for us and not for the room. */
    private static final List<String> CALL = Arrays.asList(
            "يا", "يافريسلايد", "فريسلايد", "هي", "هيا", "اسمع", "اسمعي", "خدبالك",
            "freeslide", "hey", "listen");

    /** Said at the end, they make a sentence a request. */
    private static final List<String> REQUEST = Arrays.asList(
            "لي", "ليا", "عايز", "عاوز", "اعمل", "افتح", "اقفل", "روح", "بص", "قول", "قولي",
            "وريني", "ابعت", "ابعتها", "نزل", "اطلع", "بسرعه", "دلوقتي", "لوسمحت", "لو سمحت",
            "please", "now", "open", "close", "send", "go", "show");

    private Heard() {
    }

    /** Letters and digits only, lower case, with the spaces taken out: the form everything is compared in. */
    public static String flat(String words) {
        if (words == null) return "";
        return words.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static List<String> flatAll(List<String> words) {
        List<String> out = new ArrayList<>();
        for (String w : words) {
            String f = flat(w);
            if (!f.isEmpty()) out.add(f);
        }
        return out;
    }

    /** True when the whole of what was heard is a stop, once a call word in front of it is set aside. */
    public static boolean stop(String words) {
        String f = flat(words);
        if (f.isEmpty()) return false;
        for (String call : flatAll(CALL)) {
            while (f.startsWith(call) && f.length() > call.length()) f = f.substring(call.length());
        }
        return flatAll(STOP).contains(f);
    }

    /** Whether words said while we are working are meant for us, and not for someone else in the room. */
    public static boolean breaksIn(String words) {
        String f = flat(words);
        if (f.isEmpty()) return false;
        for (String call : flatAll(CALL)) if (f.startsWith(call)) return true;
        if (f.length() > 2) for (String r : flatAll(REQUEST)) if (f.endsWith(r)) return true;
        return false;
    }

    /**
     * What is left of `heard` that we did not just say ourselves. The microphone hears our own voice
     * through the speaker, and the recogniser turns it into words that look like the owner talking.
     */
    public static String without(String heard, String spoken) {
        if (heard == null) return "";
        String said = flat(spoken);
        if (said.isEmpty()) return heard;
        String[] parts = heard.trim().split("\\s+");
        int from = 0;
        while (from < parts.length && share(flat(parts[from]), said) >= 0.5) from++;
        StringBuilder rest = new StringBuilder();
        for (int i = from; i < parts.length; i++) {
            if (rest.length() > 0) rest.append(' ');
            rest.append(parts[i]);
        }
        String left = rest.toString();
        if (stop(left)) return left;
        String f = flat(left);
        // A few odd syllables are more likely our own voice, misheard, than the owner.
        return f.length() < 4 || share(f, said) >= 0.4 ? "" : left;
    }

    /** How much of part is found in whole, by pairs of letters: close enough for a recogniser. */
    static double share(String part, String whole) {
        if (part.length() < 2) return part.isEmpty() || whole.contains(part) ? 1 : 0;
        int found = 0;
        for (int i = 0; i + 2 <= part.length(); i++) {
            if (whole.contains(part.substring(i, i + 2))) found++;
        }
        return found / (double) (part.length() - 1);
    }
}
