package com.freeslide;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.KeyStore;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Everything the app remembers, including the API key, which stays in the Android keystore. */
public final class Prefs {

    private static final String ALIAS = "freeslide_key";
    private static SharedPreferences sp;

    public static final String DEF_BASE = "https://generativelanguage.googleapis.com/v1beta/openai";
    public static final String DEF_MODEL = "gemini-3.5-flash-lite";
    public static final String DEF_RELAY = "https://freeslide-relay.onrender.com";

    /**
     * What a chat answer uses first. The lite model is built for high-volume agent work and reads thin
     * in conversation; this is the strongest Flash on the free tier, and it has its own daily allowance,
     * so a question does not eat the run loop's quota. The run loop keeps the fast model.
     */
    public static final String ANSWER_MODEL = "gemini-3.8-flash";

    /**
     * Tried in order when a model answers with an error that another model can survive
     * (busy, gone, not on the plan). These are the ids Google lists today for the Gemini
     * API; the app only uses them when the endpoint is Google's.
     */
    public static final String[] GEMINI_CHAIN = {
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.6-flash",
            "gemini-helium",
            "gemini-4-hydrogen"
    };

    /** A model that just refused or timed out sits at the back of the queue for an hour. */
    private static final long BAD_MS = 60 * 60 * 1000L;

    public static void init(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("freeslide", Context.MODE_PRIVATE);
    }

    private static SharedPreferences p() {
        return sp;
    }

    public static String baseUrl() {
        String v = p().getString("base_url", DEF_BASE);
        if (v == null) v = DEF_BASE;
        v = v.trim();
        while (v.endsWith("/")) v = v.substring(0, v.length() - 1);
        return v.isEmpty() ? DEF_BASE : v;
    }

    public static void setBaseUrl(String v) {
        p().edit().putString("base_url", v.trim()).apply();
    }

    public static String model() {
        String v = p().getString("model", DEF_MODEL);
        return v == null ? DEF_MODEL : v.trim();
    }

    public static void setModel(String v) {
        p().edit().putString("model", v.trim()).apply();
    }

    /** The models to try, in order: what the owner typed (commas allowed), then the fallbacks. */
    public static List<String> chain() {
        List<String> all = new ArrayList<>();
        for (String part : model().split(",")) {
            String m = part.trim();
            if (!m.isEmpty()) all.add(m);
        }
        if (baseUrl().contains("generativelanguage.googleapis.com")) {
            for (String m : GEMINI_CHAIN) all.add(m);
        }
        if (all.isEmpty()) all.add(DEF_MODEL);
        LinkedHashSet<String> good = new LinkedHashSet<>();
        LinkedHashSet<String> bad = new LinkedHashSet<>();
        for (String m : all) {
            if (isBad(m)) bad.add(m);
            else good.add(m);
        }
        List<String> out = new ArrayList<>(good);
        out.addAll(bad);
        return out;
    }

    /** The models a chat answer tries, in order: the strong one, then the usual chain. */
    public static List<String> answerChain() {
        List<String> out = new ArrayList<>();
        if (baseUrl().contains("generativelanguage.googleapis.com") && !isBad(ANSWER_MODEL)) {
            out.add(ANSWER_MODEL);
        }
        for (String m : chain()) {
            if (!out.contains(m)) out.add(m);
        }
        return out;
    }

    public static void markBad(String model) {
        try {
            JSONObject o = badMap();
            o.put(model, System.currentTimeMillis());
            p().edit().putString("bad_models", o.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void markGood(String model) {
        try {
            JSONObject o = badMap();
            if (o.has(model)) {
                o.remove(model);
                p().edit().putString("bad_models", o.toString()).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject badMap() {
        try {
            return new JSONObject(p().getString("bad_models", "{}"));
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private static boolean isBad(String model) {
        try {
            long at = badMap().optLong(model, 0);
            return at > 0 && System.currentTimeMillis() - at < BAD_MS;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String lastGoodModel() {
        return p().getString("last_good", "");
    }

    public static void setLastGoodModel(String m) {
        p().edit().putString("last_good", m).apply();
    }

    /** Ask first, then start on go. On unless the owner turns it off. */
    public static boolean askGo() {
        return p().getBoolean("ask_go", true);
    }

    public static void setAskGo(boolean v) {
        p().edit().putBoolean("ask_go", v).apply();
    }

    /** A second, small model that answers only: done, risky, stale. On unless the owner turns it off. */
    public static boolean decider() {
        return p().getBoolean("decider", true);
    }

    public static void setDecider(boolean v) {
        p().edit().putBoolean("decider", v).apply();
    }

    /** The runaway ceiling. 0 means no ceiling at all: the run goes until the task is done or it stops itself. */
    public static int maxSteps() {
        android.content.SharedPreferences sp = p();
        int v = sp.getInt("max_steps", 30);
        // 400 was the old default, and a phone that saved it keeps it. 30 is the cap now: a task that
        // needs more than that is a task that is not moving.
        if (!sp.getBoolean("max_steps_30", false)) {
            if (v > 30) {
                v = 30;
                sp.edit().putInt("max_steps", 30).apply();
            }
            sp.edit().putBoolean("max_steps_30", true).apply();
        }
        return v;
    }

    public static void setMaxSteps(int v) {
        p().edit().putInt("max_steps", Math.max(0, v)).apply();
    }

    /** The other half of the runaway guard, in minutes. 0 means no time ceiling. */
    public static int maxMinutes() {
        return p().getInt("max_minutes", 0);
    }

    public static void setMaxMinutes(int v) {
        p().edit().putInt("max_minutes", Math.max(0, v)).apply();
    }

    public static String apiToken() {
        String t = p().getString("api_token", "");
        if (t == null || t.length() < 16) {
            t = freshToken();
            p().edit().putString("api_token", t).apply();
        }
        return t;
    }

    public static String newApiToken() {
        String t = freshToken();
        p().edit().putString("api_token", t).apply();
        return t;
    }

    private static String freshToken() {
        java.security.SecureRandom r = new java.security.SecureRandom();
        byte[] b = new byte[24];
        r.nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    /** The key an AI must present. The phone is the authority: revoking it here cuts callers off. */
    public static String aiKey() {
        String k = p().getString("ai_key", "");
        if (k == null || k.length() < 16) {
            k = freshToken();
            p().edit().putString("ai_key", k).apply();
        }
        return k;
    }

    public static String rotateAiKey() {
        String k = freshToken();
        p().edit().putString("ai_key", k).apply();
        return k;
    }

    public static String relayUrl() {
        String v = p().getString("relay_url", DEF_RELAY);
        return v == null ? DEF_RELAY : v.trim();
    }

    public static void setRelayUrl(String v) {
        p().edit().putString("relay_url", v.trim()).apply();
    }

    public static String relayKey() {
        String v = p().getString("relay_key", "");
        return v == null ? "" : v.trim();
    }

    public static void setRelayKey(String v) {
        p().edit().putString("relay_key", v.trim()).apply();
    }

    public static boolean askRisky() {
        return p().getBoolean("ask_risky", true);
    }

    public static void setAskRisky(boolean v) {
        p().edit().putBoolean("ask_risky", v).apply();
    }

    public static boolean askedBattery() {
        return p().getBoolean("asked_battery", false);
    }

    public static void setAskedBattery(boolean v) {
        p().edit().putBoolean("asked_battery", v).apply();
    }

    public static boolean apiLan() {
        return p().getBoolean("api_lan", false);
    }

    public static void setApiLan(boolean v) {
        p().edit().putBoolean("api_lan", v).apply();
    }

    public static int apiPort() {
        return p().getInt("api_port", 8765);
    }

    public static String apiKey() {
        return decrypt(p().getString("api_key", null));
    }

    public static void setApiKey(String v) {
        p().edit().putString("api_key", encrypt(v == null ? "" : v.trim())).apply();
    }

    public static boolean hasKey() {
        return !apiKey().isEmpty();
    }

    /** Optional: the Tavily key, when the owner saved one for real article links. */
    public static String tavilyKey() {
        return decrypt(p().getString("tavily_key", null));
    }

    public static void setTavilyKey(String v) {
        p().edit().putString("tavily_key", encrypt(v == null ? "" : v.trim())).apply();
    }

    public static boolean hasTavily() {
        return !tavilyKey().isEmpty();
    }

    // ---- run history ----

    public static void addRun(String goal, String outcome, int steps, long seconds) {
        try {
            JSONArray arr = runs();
            JSONObject o = new JSONObject();
            o.put("goal", goal.length() > 90 ? goal.substring(0, 90) : goal);
            o.put("outcome", outcome);
            o.put("steps", steps);
            o.put("seconds", seconds);
            o.put("at", System.currentTimeMillis());
            JSONArray out = new JSONArray();
            out.put(o);
            for (int i = 0; i < arr.length() && i < 19; i++) out.put(arr.get(i));
            p().edit().putString("runs", out.toString()).apply();
        } catch (Throwable t) {
            // history is a nicety, never a reason to fail a run
        }
    }

    public static JSONArray runs() {
        try {
            String s = p().getString("runs", "[]");
            return new JSONArray(s == null ? "[]" : s);
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    // ---- the key ----

    private static SecretKey secret() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        KeyStore.Entry e = ks.getEntry(ALIAS, null);
        if (e instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) e).getSecretKey();
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return kg.generateKey();
    }

    private static String encrypt(String plain) {
        if (plain.isEmpty()) return "";
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, secret());
            return Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":" +
                    Base64.encodeToString(c.doFinal(plain.getBytes("UTF-8")), Base64.NO_WRAP);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String decrypt(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        try {
            String[] parts = stored.split(":");
            if (parts.length != 2) return "";
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }
}
