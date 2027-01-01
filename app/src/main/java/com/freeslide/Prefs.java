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
    public static final String DEF_MODEL = Defaults.MODEL;
    public static final String DEF_RELAY = "https://freeslide-relay.onrender.com";

    /**
     * What a chat answer uses first. The lite model is built for high-volume agent work and reads thin
     * in conversation; this is the strongest Flash on the free tier, and it has its own daily allowance,
     * so a question does not eat the run loop's quota. The run loop keeps the fast model.
     */
    public static final String ANSWER_MODEL = Defaults.ANSWER_MODEL;

    /**
     * Tried in order when a model answers with an error that another model can survive
     * (busy, gone, not on the plan). These are the ids Google lists today for the Gemini
     * API; the app only uses them when the endpoint is Google's.
     */
    public static final String[] GEMINI_CHAIN = Defaults.CHAIN;

    /** A model that just refused or timed out sits at the back of the queue for an hour. */
    private static final long BAD_MS = 60 * 60 * 1000L;

    public static void init(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("freeslide", Context.MODE_PRIVATE);
        // Every way into the app passes here, so this is where the log file learns where to live, and
        // where the credit store gets a context that does not depend on the session service running.
        Journal.init(c.getApplicationContext());
        CreditStore.initApp(c.getApplicationContext());
        CheckpointStore.initApp(c.getApplicationContext());
    }

    /** The same store, for the parts of the app that keep their own counters. */
    /** When screen control was last seen on, wall clock, 0 when it has never been seen on this install. */
    public static long screenOnAt() {
        try {
            return p().getLong("screen_on_at", 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    static void setScreenOnAt(long at) {
        try {
            p().edit().putLong("screen_on_at", at).apply();
        } catch (Throwable ignored) {
        }
    }

    static SharedPreferences prefs() {
        return p();
    }

    private static SharedPreferences p() {
        return sp;
    }

    // ---- provider: Gemini by default, or any OpenAI-compatible endpoint with its own key ----

    public static final String PROVIDER_GEMINI = "gemini";
    public static final String PROVIDER_OPENROUTER = "openrouter";
    public static final String PROVIDER_CUSTOM = "custom";
    public static final String OR_BASE = "https://openrouter.ai/api/v1";
    public static final String OR_MODEL = "z-ai/glm-5.3:free";

    public static String provider() {
        String v = p().getString("provider", PROVIDER_GEMINI);
        return v == null || v.trim().isEmpty() ? PROVIDER_GEMINI : v.trim();
    }

    /** Switching provider also moves the model and the key, so a stale one cannot be used by accident. */
    public static void setProvider(String v) {
        String from = provider();
        String to = v == null ? PROVIDER_GEMINI : v.trim();
        applyPolicyChange(KeyChange.forSetting(from, to, "provider"));
        p().edit().putString("provider", to).apply();
        if (to.equals(PROVIDER_OPENROUTER) && !from.equals(PROVIDER_OPENROUTER)) {
            setModel(OR_MODEL);
        } else if (to.equals(PROVIDER_GEMINI) && !from.equals(PROVIDER_GEMINI)) {
            setModel(DEF_MODEL);
        }
    }

    public static String providerLabel() {
        String v = provider();
        if (v.equals(PROVIDER_OPENROUTER)) return "OpenRouter";
        if (v.equals(PROVIDER_CUSTOM)) return "Custom";
        return "Gemini";
    }

    public static String baseUrl() {
        if (provider().equals(PROVIDER_OPENROUTER)) return OR_BASE;
        String v = p().getString("base_url", DEF_BASE);
        if (v == null) v = DEF_BASE;
        v = v.trim();
        while (v.endsWith("/")) v = v.substring(0, v.length() - 1);
        return v.isEmpty() ? DEF_BASE : v;
    }

    public static void setBaseUrl(String v) {
        String from = baseUrl();
        String to = v == null ? "" : v.trim();
        applyPolicyChange(KeyChange.forSetting(from, to, "endpoint"));
        p().edit().putString("base_url", to).apply();
    }

    public static String model() {
        String v = p().getString("model", DEF_MODEL);
        return v == null ? DEF_MODEL : v.trim();
    }

    /** The voice the owner picked, or empty when none was picked: empty means the model's default. */
    /** True once the introduction has been shown, whether it was read or skipped. */
    public static boolean onboardingSeen() {
        return p().getBoolean("onboardingSeen", false);
    }

    public static void setOnboardingSeen(boolean seen) {
        p().edit().putBoolean("onboardingSeen", seen).apply();
    }

    public static String liveVoice() {
        String v = p().getString("liveVoice", "");
        return v == null ? "" : v.trim();
    }

    /** Saved only when the picker commits a page; a cancelled drag never reaches this. */
    public static void setLiveVoice(String v) {
        p().edit().putString("liveVoice", v == null ? "" : v.trim()).apply();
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
        // A rotated key is always a different key, so the declaration it voids goes with it.
        applyPolicyChange(KeyChange.plan(apiKey(), k, billingTier() != Prices.Tier.UNKNOWN, Live.active));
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

    /**
     * What the owner says about his Google project: Free, Paid or Unknown.
     *
     * The app cannot see whether a billing account is linked to the project, and must not pretend to.
     * Unknown is the default, and unknown is priced as paid. It is reset to Unknown whenever the key,
     * the provider or the endpoint changes, because a declaration is about one project on one endpoint.
     */
    public static Prices.Tier billingTier() {
        String v = p().getString("billing_tier", "unknown");
        if ("free".equals(v)) return Prices.Tier.FREE;
        if ("paid".equals(v)) return Prices.Tier.PAID;
        return Prices.Tier.UNKNOWN;
    }

    public static void setBillingTier(Prices.Tier tier) {
        String v = tier == Prices.Tier.FREE ? "free" : (tier == Prices.Tier.PAID ? "paid" : "unknown");
        p().edit().putString("billing_tier", v).apply();
        Journal.line("billing tier declared " + v);
        Live.closeForPolicyChange("the billing tier changed to " + v);
    }

    /**
     * Apply a change to the key, the provider or the endpoint.
     *
     * A declaration belongs to one key, one provider and one endpoint, so a real change voids it. A
     * value that did not actually change does nothing at all. Either way, a real change closes an open
     * voice session immediately, even when there was no declaration left to reset.
     */
    private static void applyPolicyChange(KeyChange.Plan plan) {
        if (plan == null || !plan.changed) return;
        boolean declared = !"unknown".equals(p().getString("billing_tier", "unknown"));
        if (plan.resetTier && declared) {
            p().edit().putString("billing_tier", "unknown").apply();
        }
        Journal.line("billing: " + plan.why + (declared ? "; the declaration went back to unknown" : ""));
        if (plan.closeLive) Live.closeForPolicyChange(plan.why);
    }

    /** How many free credits a day, and the paid budget. His to set; the defaults are the plan's. */
    public static int creditAllowance() {
        return p().getInt("credit_allowance", 1000);
    }

    public static void setCreditAllowance(int credits) {
        p().edit().putInt("credit_allowance", Math.max(0, credits)).apply();
    }

    public static boolean paidEnabled() {
        return p().getBoolean("paid_enabled", false);
    }

    /** Set when Google answers the grounded call with 404: the path is off until it is cleared. */
    public static boolean groundedDead() {
        return p().getBoolean("grounded_dead", false);
    }

    public static void setGroundedDead(boolean dead) {
        p().edit().putBoolean("grounded_dead", dead).apply();
    }

    public static void setPaidEnabled(boolean on) {
        p().edit().putBoolean("paid_enabled", on).apply();
    }

    public static int paidCapCents() {
        return p().getInt("paid_cap_cents", 500);
    }

    public static void setPaidCapCents(int cents) {
        p().edit().putInt("paid_cap_cents", Math.max(0, cents)).apply();
    }

    /** How long the cursor takes to reach a control: Deliberate, Balanced (the default) or Fast. */
    public static int actionSpeed() {
        return p().getInt("action_speed", Speeds.BALANCED);
    }

    public static void setActionSpeed(int speed) {
        p().edit().putInt("action_speed", speed).apply();
    }

    public static int approachMs() {
        return Speeds.approachMs(actionSpeed());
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

    /** Where the owner last put the bar, or -1 when they never moved it. */
    public static int barY() {
        return p().getInt("bar_y", -1);
    }

    public static void setBarY(int y) {
        p().edit().putInt("bar_y", y).apply();
    }

    /** The clean view: the bar and the pointer out of the way for a moment. */
    public static boolean clean() {
        return p().getBoolean("clean", false);
    }

    /** Diagnostics: off until seven taps on the version line in Settings, and it stays on until turned off. */
    public static boolean diagnostics() {
        return p().getBoolean("diagnostics", false);
    }

    public static void setDiagnostics(boolean on) {
        p().edit().putBoolean("diagnostics", on).apply();
    }

    public static void setClean(boolean on) {
        p().edit().putBoolean("clean", on).apply();
    }

    public static int apiPort() {
        return p().getInt("api_port", 8765);
    }

    /** The key of the provider in use: each provider keeps its own, encrypted with the keystore. */
    public static String apiKey() {
        String v = provider();
        if (v.equals(PROVIDER_OPENROUTER)) return decrypt(p().getString("or_key", null));
        if (v.equals(PROVIDER_CUSTOM)) return decrypt(p().getString("custom_key", null));
        return decrypt(p().getString("api_key", null));
    }

    /**
     * Save the key for the provider in use.
     *
     * Saving the same key again changes nothing: the billing declaration stays and no voice session is
     * closed. Saving a different one voids the declaration and closes an open session at once, because
     * the declaration was about the old key and the open socket is still using it.
     */
    public static void setApiKey(String v) {
        String prov = provider();
        String slot = prov.equals(PROVIDER_OPENROUTER) ? "or_key"
                : prov.equals(PROVIDER_CUSTOM) ? "custom_key" : "api_key";
        String after = v == null ? "" : v.trim();
        // What the owner already answered about his project is kept when the key is the same one it was
        // answered for: saving the same key again, or a first save after the wizard asked, must not send him
        // back to a question he answered. A different key voids it, because the declaration was about the old
        // key and the new one may sit on a different project.
        Prices.Tier declared = billingTier();
        boolean sameKey = apiKey().equals(after);
        applyPolicyChange(KeyChange.plan(apiKey(), after, declared != Prices.Tier.UNKNOWN, Live.active));
        if (sameKey && declared != Prices.Tier.UNKNOWN) setBillingTier(declared);
        p().edit().putString(slot, encrypt(after)).apply();
    }

    /** True when this provider can run voice: the Live API is Google's. */
    /**
     * Voice needs a provider that speaks the Live protocol, which today means Gemini. It is asked of
     * the provider, not guessed from the address text, and when it is false the call screen says why
     * instead of the button quietly doing nothing.
     */
    public static boolean voiceAvailable() {
        return PROVIDER_GEMINI.equals(provider());
    }

    /** The line the call screen shows when voice is not available on the chosen provider. */
    public static String voiceUnavailableWhy() {
        return "Voice needs the Gemini provider. This phone is set to " + providerLabel()
                + ". Change it in Settings, Provider, Gemini.";
    }

    public static boolean hasKey() {
        return !apiKey().isEmpty();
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
