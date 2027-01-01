package com.freeslide;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A second, small opinion on the fastest model in the list. It answers three bounded questions
 * and nothing else: is the task done, is this next action risky, has the plan gone stale. It never
 * rewrites the plan, it runs off to the side while the planner is thinking, and if it fails the run
 * carries on without it.
 */
public final class Decider {

    public static final class Say {
        public final int step;
        public final boolean done;
        public final boolean risky;
        public final boolean stale;
        public final String why;

        Say(int step, boolean done, boolean risky, boolean stale, String why) {
            this.step = step;
            this.done = done;
            this.risky = risky;
            this.stale = stale;
            this.why = why == null ? "" : why;
        }
    }

    private static final ExecutorService EX = Executors.newSingleThreadExecutor();
    private static volatile Say latest;
    private static volatile int fails = 0;
    private static volatile long offUntil = 0;
    /** Whether the plain sentence about the quick check being off has been said in this run. */
    private static volatile boolean saidWhy = false;

    /** A new run starts able to say it again. */
    public static void reset() {
        saidWhy = false;
    }

    private static final String PROMPT =
            "You answer three questions about an Android phone task. Answer with one JSON object and nothing else, "
                    + "no prose, no code fence: {\"done\":true|false,\"risky\":true|false,\"stale\":true|false,\"why\":\"six words at most\"}. "
                    + "done: is the task in the goal finished, judging only from the screen shown? "
                    + "risky: would the next action spend money, send a message, delete something, or change a system setting? "
                    + "stale: does the screen have nothing to do with the goal?";

    public static boolean on() {
        return Prefs.decider() && System.currentTimeMillis() > offUntil;
    }

    public static Say forStep(int step) {
        Say s = latest;
        return s != null && s.step == step ? s : null;
    }

    /** Fire and forget: the answer is picked up at the start of the next step. */
    public static void ask(Context c, final int step, final String goal, final String screen, final String commands) {
        if (!on()) return;
        final String base = Prefs.baseUrl();
        final String key = Prefs.apiKey();
        List<String> chain = Prefs.chain();
        // The check runs on a different model than the planner when one is set, so a second look is
        // really a second look. When there is only one model, it is the same one, and the app says so
        // rather than calling it independent.
        final String planner = Prefs.model();
        String pick = null;
        for (String m : chain) {
            if (m != null && !m.equals(planner)) {
                pick = m;
                break;
            }
        }
        final String model = pick != null ? pick : (chain.isEmpty() ? planner : chain.get(0));
        EX.submit(() -> {
            try {
                Say s = call(base, key, model, step, goal, screen, commands);
                if (s != null) {
                    latest = s;
                    fails = 0;
                }
            } catch (Throwable t) {
                // Two of these are not faults at all: no ledger, or no credits left. They used to be
                // counted as three failures and then reported as "IllegalStateException", which named
                // the class and hid the reason. They are said plainly, once, and they do not disable
                // the check for ten minutes.
                String why = t.getMessage() == null ? "" : t.getMessage();
                boolean known = SecondOpinion.known(why);
                Journal.line("the quick check did not run: " + t.getClass().getSimpleName()
                        + (why.isEmpty() ? "" : ": " + why));
                if (known) {
                    // Said once per run: written on every step, the journal filled with the same sentence and the
                    // owner could not tell how often his own verification was switching itself off.
                    if (!saidWhy) {
                        saidWhy = true;
                        Journal.line(SecondOpinion.line(why));
                    }
                } else if (why.startsWith("HTTP ")) {
                    // A provider status is not a fault to trace: it is the model being unavailable, and the stack of
                    // an exception whose message is "HTTP 429" tells the owner nothing except that something is
                    // wrong. One line, and the run carries on under its own rules. It still counts as a failure, so
                    // the second opinion still steps aside after three in a row.
                    Journal.line("the quick check did not run: the model answered " + why
                            + ", so this step was checked by the run's own rules only");
                } else {
                    Journal.line(Crash.stack(t));
                }
                if (known) {
                    offUntil = System.currentTimeMillis() + 60_000L;
                    return;
                }
                fails++;
                // Three failures in a row and it steps aside for ten minutes: the run matters more.
                if (fails >= 3) {
                    offUntil = System.currentTimeMillis() + 10 * 60 * 1000L;
                    Journal.line("the quick check is resting after " + fails + " failures: "
                            + t.getClass().getSimpleName() + (why.isEmpty() ? "" : ": " + why));
                }
            }
        });
    }

    private static Say call(String base, String key, String model, int step, String goal, String screen, String commands)
            throws Exception {
        // The second opinion is a model call like every other one, so its payload is built by the same
        // boundary: the screen it reads is scrubbed on the way out, not at the place it was collected.
        List<Msg> msgs = new java.util.ArrayList<>();
        msgs.add(new Msg("system", PROMPT, null));
        msgs.add(new Msg("user", "goal: " + cut(goal, 300)
                + "\nscreen: " + cut(screen, 900)
                + "\ncommands just run: " + cut(commands, 300), null));
        Outbound.Payload out = Outbound.body(model, msgs, false, 60);
        if (out.removed > 0) {
            Journal.line("privacy: scrubbed the second opinion's screen text before sending");
        }

        // The second opinion is a model call like any other, so it reserves before it runs and settles
        // after. It cannot spend credits the balance does not have, and a refusal here just means the
        // decider stays quiet and the run carries on without it.
        String reqId = "d" + step + "-" + Long.toString(System.currentTimeMillis(), 36);
        int estimate = 1;
        // The forced minimum of one micro-dollar is what stopped the second opinion on a fresh balance: a free
        // model was priced at zero and then asked for as if it cost money, so the ledger refused it and every run
        // carried on unverified. The price is the price.
        long microUsd = SecondCost.microUsd(Prices.costMicroUsd(model, 1000, 200, Prefs.billingTier(),
                Prefs.baseUrl(), System.currentTimeMillis()));
        if (microUsd < 0) throw new IllegalStateException("there is no price for the second opinion");
        Credits ledger = CreditStore.get();
        if (ledger == null) throw new IllegalStateException("no credit ledger");
        if (ledger.reserve(reqId, model, "second opinion", estimate, microUsd) != Credits.Result.OK) {
            throw new IllegalStateException("no credits for the second opinion");
        }
        boolean settled = false;
        boolean sent = false;
        boolean zeroUsage = false;
        HttpURLConnection conn = (HttpURLConnection) new URL(base + "/chat/completions").openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + key);
            byte[] payload = out.bytes();
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            // From here the provider has the request, so a failure is not proof that nothing was billed.
            sent = true;
            int code = conn.getResponseCode();
            if (code >= 400 && code < 500 && code != 408) zeroUsage = true;
            if (code < 200 || code > 299) throw new IllegalStateException("HTTP " + code);
            InputStream in = conn.getInputStream();
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
            int tokens = Usage.tokensFrom(sb.toString());
            if (tokens > 0) {
                ledger.settle(reqId, Credits.creditsForTokens(tokens),
                        Math.max(0L, Prices.costMicroUsd(model, tokens, 0, Prefs.billingTier(), Prefs.baseUrl(), System.currentTimeMillis())), "provider");
            } else {
                ledger.settleUnknown(reqId, "the second opinion reported no usage");
            }
            settled = true;
            return parse(step, sb.toString());
        } finally {
            // A refund only when the request provably never reached the provider or was refused before
            // it did any work. Anything else stays pending, because a timeout is not proof of zero.
            if (!settled) {
                if (zeroUsage || !sent) ledger.refund(reqId, "the second opinion never ran");
                else ledger.settleUnknown(reqId, "the second opinion did not answer");
            }
            conn.disconnect();
        }
    }

    private static Say parse(int step, String raw) {
        int a = raw.indexOf('{');
        int b = raw.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            JSONObject o = new JSONObject(raw.substring(a, b + 1));
            return new Say(step, o.optBoolean("done", false), o.optBoolean("risky", false),
                    o.optBoolean("stale", false), o.optString("why", ""));
        } catch (Throwable t) {
            return null;
        }
    }

    private static String cut(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n);
    }
}
