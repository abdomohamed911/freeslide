package com.freeslide;

import java.util.Locale;

/**
 * The language a live call answers in.
 *
 * A device round had the call answer in Polish to a person who never chose Polish: nothing pinned the
 * language, so the model guessed from the room. A phone app that answers in a language the owner did not
 * choose is a first-minute failure. The rule is the phone's own language, said to the model in words and
 * sent as the speech language, and it changes only when the owner asks for another one in that call.
 */
public final class Language {

    /** The fallback when the phone will not name a language. */
    public static final String DEFAULT = "en-US";

    private Language() {
    }

    /** The phone's own language as the API wants it: "en-US", never "en_US" and never empty. */
    public static String code(String tag) {
        String t = tag == null ? "" : tag.trim().replace('_', '-');
        if (t.isEmpty()) return DEFAULT;
        String[] parts = t.split("-");
        if (parts.length == 1) return parts[0].toLowerCase(Locale.ROOT);
        String lang = parts[0].toLowerCase(Locale.ROOT);
        String region = parts[1].toUpperCase(Locale.ROOT);
        return lang + "-" + region;
    }

    /** The language's own name, in English, so the model is told the language and not a code. */
    public static String name(String code) {
        String c = code(code);
        try {
            Locale l = Locale.forLanguageTag(c);
            String n = l.getDisplayLanguage(Locale.ENGLISH);
            if (n != null && !n.trim().isEmpty()) return n;
        } catch (Throwable ignored) {
        }
        return "English";
    }

    /** The instruction that pins the call's language, said plainly enough that a model cannot guess. */
    public static String instruction(String code) {
        String c = code(code);
        // English only, which is what he asked for. The voice system prompt used to say "Speak his language" as
        // well, so the two halves of the same instruction disagreed and the room decided the answer.
        return "Answer in English and nothing else, whatever the room sounds like. Change language only if he asks"
                + " you to in this call, and then stay in the one he asked for. The phone's own language is "
                + name(c) + " (" + c + ").";
    }

    /** The speech configuration for the call: the voice, and the language it must speak. */
    public static String speechJson(String voiceJson, String code) {
        String v = voiceJson == null ? "" : voiceJson.trim();
        String c = code(code);
        if (v.isEmpty()) return "{\"languageCode\":\"" + c + "\"}";
        if (!v.startsWith("{")) return "{\"languageCode\":\"" + c + "\"}";
        return "{\"languageCode\":\"" + c + "\"," + v.substring(1);
    }
}
