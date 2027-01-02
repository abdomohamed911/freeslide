package com.freeslide;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Talks to any OpenAI-compatible endpoint and refuses to let one bad answer end a run.
 * A model that is busy, rate limited or gone is retried with a widening pause, then the
 * next model in the chain is tried. Only a rejected key stops everything.
 */
public final class Model {


    public interface Cb {
        void onDelta(String s);

        void onNote(String s);

        boolean stopped();
    }

    public static class Result {
        public String text = "";
        public String error;
        public boolean fatal;
        public String model = "";
        public long ms;
        /** True when nothing ran because the day's allowance is spent: the text says so in one line. */
        public boolean quotaSpent;
        /** True when nothing ran because every model was paid and paid requests are off. */
        public boolean paidOff;
    }

    private static class Attempt {
        boolean ok;
        String text = "";
        String reason = "";
        boolean modelProblem;
        boolean badKey;
        boolean partial;
        long retryAfterMs;
        /** Tokens the provider says the request used, or 0 when it did not say. */
        int tokens;
        /** True once the request was actually written to the provider: after that, it may have been billed. */
        boolean sent;
        /** True when the provider's answer proves nothing was billable (a validation or auth refusal). */
        boolean zeroUsage;
    }

    /**
     * Whether this model may run right now.
     *
     * A free model on the Developer API always may. Anything else may only when paid requests are on.
     * This is what makes the fallback a fallback rather than a refusal: a paid model at the front of
     * the chain is skipped, not fatal.
     */
    /**
     * True when the connection test is running.
     *
     * The owner's rule is that while the tier is Unknown nothing runs except the connection test, because a new user
     * has to be able to prove the key before choosing a tier. Nothing else reads this, so no other request is let
     * through by it.
     */
    private static volatile boolean testing = false;

    public static boolean eligible(String model) {
        if (testing) return Routing.eligible(model, true, Prefs.baseUrl(), Prices.Tier.PAID);
        return Routing.eligible(model, Prefs.paidEnabled(), Prefs.baseUrl(), Prefs.billingTier());
    }

    /** The first model in the list that may run, or "" when none may. */
    public static String firstEligible(List<String> wanted) {
        return Routing.firstEligible(wanted, Prefs.paidEnabled(), Prefs.baseUrl(), Prefs.billingTier());
    }

    /**
     * Models whose quota is gone for the day, so a run does not spend minutes asking them again.
     *
     * 3.6-flash answered 429 with a retry delay of 5568 seconds: that is the day's allowance spent, not a
     * spike. Retrying it is three and a half minutes of a run standing still, which is what the tester
     * measured before hydrogen did the work.
     */
    private static final java.util.Set<String> OUT_FOR_THE_DAY =
            java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<String>());

    /** A new run starts with every model allowed again: the day may have turned over. */
    public static void clearOutForTheDay() {
        OUT_FOR_THE_DAY.clear();
    }

    /** A day-long wait is the quota, not a spike. Five minutes is well past any spike this app has seen. */
    static boolean outForTheDay(long retryAfterMs) {
        return retryAfterMs >= 300000L;
    }

    /** Every request gets an id of its own, so a retry can never be mistaken for the same request. */
    private static final java.util.concurrent.atomic.AtomicLong SEQ =
            new java.util.concurrent.atomic.AtomicLong();
    private static String nextRequestId() {
        return "m" + SEQ.incrementAndGet() + "-" + Long.toString(System.currentTimeMillis(), 36);
    }

    private static volatile HttpURLConnection current;
    /** Set by the run when the model it is using keeps answering without acting: start from the next one. */
    public static volatile boolean useBackup = false;

    public static void cancel() {
        HttpURLConnection c = current;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    /** One short answer, no commands: what it will do, then the plan. Used before a task starts. */
    public static String plan(String goal) {
        List<Msg> msgs = new ArrayList<>();
        msgs.add(new Msg("system",
                "You are Freeslide, an agent that will operate the owner's Android phone. The owner has just asked for "
                        + "a task. Do not act yet and do not write commands. Answer in two short parts and nothing else: "
                        + "first one sentence saying what you understood and what you will do, then a line starting with "
                        + "'plan:' followed by two or three short moves separated by |. Plain words, no markdown.", null));
        msgs.add(new Msg("user", "TASK: " + goal, null));
        List<String> chain = Prefs.chain();
        String model = firstEligible(chain);
        if (model.isEmpty()) model = firstEligible(java.util.Collections.singletonList(Prefs.model()));
        Cb quiet = new Cb() {
            public void onDelta(String s) { }
            public void onNote(String s) { }
            public boolean stopped() { return false; }
        };
        if (model.isEmpty()) {
            Journal.line("model: the plan was skipped because every model in the chain is paid and paid requests are off");
            return "";
        }
        Attempt a = oneShot(model, msgs, quiet, false, "plan");
        if (a.ok && a.text != null && !a.text.trim().isEmpty()) return a.text.trim();
        return "";
    }

    /**
     * One short call outside the task loop: the plan, the triage, the connection test.
     *
     * These used to call the endpoint directly, which made them the calls nobody could account for.
     * They now reserve and settle exactly like a task step, and the three usage states apply to them
     * too: a refusal before the provider did any work is refunded, a reported count is settled, and
     * anything else stays pending at its estimate.
     */
    private static Attempt oneShot(String model, List<Msg> msgs, Cb cb, boolean stream, String what) {
        Attempt a = new Attempt();
        String reqId = nextRequestId();
        int estimate = Credits.estimateFor(msgs, 400);
        long microUsd = Prices.costMicroUsd(model, estimate * 1000, 0, Prefs.billingTier(),
                Prefs.baseUrl(), System.currentTimeMillis());
        if (microUsd < 0) {
            a.reason = "there is no price for " + model + " in this build, so it was not sent";
            return a;
        }
        Credits ledger = CreditStore.get();
        if (ledger == null) {
            a.reason = "the credit ledger is not available, so nothing was sent to the model";
            return a;
        }
        if (ledger.reserve(reqId, model, what, estimate, microUsd) != Credits.Result.OK) {
            a.reason = ledger.note();
            Journal.line("credits: " + model + " not called: " + a.reason);
            return a;
        }
        a = once(model, msgs, cb, stream);
        if (a.tokens > 0) {
            long actual = Prices.costMicroUsd(model, a.tokens, 0, Prefs.billingTier(),
                    Prefs.baseUrl(), System.currentTimeMillis());
            int charged = Credits.creditsForTokens(a.tokens);
            ledger.settle(reqId, charged, Math.max(0L, actual), "provider");
            lastSettle = describeSettle(charged, a.tokens, true);
            lastModel = model;
            Journal.line("credits: settled " + lastSettle);
        } else if (a.zeroUsage || !a.sent) {
            ledger.refund(reqId, a.reason == null ? "the call never ran" : a.reason);
        } else if (!Credits.chargeable(a.ok, a.text)) {
            // The turn did not happen, so it costs nothing: charging the estimate for an answer the owner
            // never got is the sort of thing that gets an app one-starred. The estimate line stays for the
            // turns that do answer and report no usage.
            ledger.refund(reqId, a.reason == null ? "the model did not answer" : a.reason);
            lastSettle = "0 credits, because the call did not go through";
            Journal.line("credits: refunded, " + lastSettle);
        } else {
            ledger.settleUnknown(reqId, a.reason == null ? "the provider did not report usage" : a.reason);
            lastSettle = describeSettle(estimate, 0, false);
            Journal.line("credits: settled " + lastSettle + " (pending, the provider reported nothing)");
        }
        return a;
    }

    /**
     * Why nothing was sent, in the owner's words: the billing tier when it is unknown, otherwise what
     * the endpoint says is wrong. The safe defaults are untouched; only the sentence is new.
     */
    public static String blockedReason() {
        return Advice.blockedReason(Prefs.billingTier(), Routing.reason(Prefs.baseUrl()));
    }

    /** What the owner's message is: a question to answer, a question that needs a search, or a task. */
    public static final class Ask {
        public String kind = "talk";
        public String reply = "";
        public String goal = "";
        public String query = "";
    }

    /** One line in the chat per run when a slower model takes over, not one per step. */
    private static volatile boolean switchSaid = false;

    private static final String TRIAGE =
            "You are Freeslide, an assistant living on the owner's own Android phone. He writes one message; you decide "
                    + "what it is and, when it is a question, you answer it yourself. JSON only, no markdown, nothing outside "
                    + "the JSON.\n"
                    + "- Your default is to answer. Most messages are questions you can answer from what you know and from "
                    + "thinking: what something means, how it works, why it happens, what you think of it, how to do "
                    + "something, an explanation, a comparison, advice, an opinion, a definition, a translation. Answer those "
                    + "with kind talk and put the answer itself in reply. Do not search for them, and never answer a "
                    + "question with \"let me look that up\".\n"
                    + "- Search (kind talk with a search) only when the answer has to be current or checkable and you cannot "
                    + "be sure of it: news, a score or a result, a lineup, a price, a schedule or an opening time, who "
                    + "currently plays for a club or holds a role, something that changed in the last weeks, or a specific "
                    + "fact you do not know. Write the search as the words someone would type into a search box, in the "
                    + "language that will find it. If you know the answer and it does not change, answer it instead of "
                    + "searching.\n"
                    + "- Never search for the time, the date, the day, the battery, the storage, the network or this phone's "
                    + "model: they are in the facts below, and you answer them from there.\n"
                    + "- A greeting, thanks, or small talk is talk with a short reply.\n"
                    + "- If the answer lives inside an app on this phone (a message, a chat, a photo, an alarm, a setting, "
                    + "what just arrived) and the facts or recent notifications below already answer it, answer it as talk. "
                    + "If they do not, it is kind task with the question as the goal: open that app, read the screen and "
                    + "answer with what you see.\n"
                    + "- Only a request to DO something on this phone (open an app, change a setting, send a message, take "
                    + "a photo, press things) is kind task. \"Use my phone to search\" is a task only if he asks the phone "
                    + "to do it.\n"
                    + "- The last few lines of the chat are there only so you can tell what \"it\", \"that\" or \"him\" means. "
                    + "A follow-up question is still a question, and you never carry a goal over from an earlier line.\n"
                    + "- The reply is your answer itself, in the owner's language: short and direct, two to five sentences "
                    + "unless the question genuinely needs more, no preamble, no restating the question, no markdown, no "
                    + "lists, plain text on one line. Say plainly when you are not sure of something.\n"
                    + "Forms:\n"
                    + "{\"kind\":\"talk\",\"reply\":\"the answer itself, plain text\"}\n"
                    + "{\"kind\":\"talk\",\"search\":\"a short search that would answer it\"}\n"
                    + "{\"kind\":\"task\",\"goal\":\"the task in one short sentence\"}";

    public static Ask triage(String text) {
        return triage(text, "", "");
    }

    public static Ask triage(String text, String facts) {
        return triage(text, facts, "");
    }

    /** recent is the last few lines of this chat, used only to resolve "it", "that", "him". */
    public static Ask triage(String text, String facts, String recent) {
        Ask out = new Ask();
        // No key is not a model problem: retrying cannot fix it, so it says where the key goes.
        String noKey = Advice.noKey(Prefs.hasKey(), Prefs.PROVIDER_CUSTOM.equals(Prefs.provider()));
        if (!noKey.isEmpty()) {
            out.kind = "talk";
            out.reply = noKey;
            return out;
        }
        List<Msg> msgs = new ArrayList<>();
        msgs.add(new Msg("system", TRIAGE
                + (facts == null || facts.isEmpty() ? "" : "\n\nWHAT THIS PHONE ALREADY KNOWS RIGHT NOW:\n" + facts
                + "\nAnything above is answered from these facts directly. Never search for the time, the date, the day, "
                + "the timezone, the battery, the storage, the network or the phone's own model: they are here."), null));
        msgs.add(new Msg("user", (recent == null || recent.trim().isEmpty() ? ""
                : "THE LAST FEW LINES OF THIS CHAT, only so you can tell what \"it\", \"that\" or \"him\" means. "
                + "Do not repeat or continue anything from it:\n" + recent + "\n\n")
                + "THE OWNER'S MESSAGE NOW:\n" + text, null));
        List<String> chain = Prefs.chain();
        String model = firstEligible(chain);
        if (model.isEmpty()) model = firstEligible(java.util.Collections.singletonList(Prefs.model()));
        Cb quiet = new Cb() {
            public void onDelta(String s) { }
            public void onNote(String s) { }
            public boolean stopped() { return false; }
        };
        if (model.isEmpty()) {
            out.kind = "talk";
            out.reply = blockedReason();
            return out;
        }
        Attempt a = oneShot(model, msgs, quiet, false, "triage");
        String raw = a.ok && a.text != null ? a.text : "";
        int i = raw.indexOf('{');
        int j = raw.lastIndexOf('}');
        if (i < 0 || j <= i) {
            out.kind = "talk";
            String trimmed = raw.trim();
            // Half a JSON object is not an answer: when that is all that came back, one plain call answers.
            out.reply = trimmed.isEmpty() || trimmed.startsWith("{") || trimmed.startsWith("```")
                    ? talk(text, facts, recent) : trimmed;
            return out;
        }
        try {
            org.json.JSONObject o = new org.json.JSONObject(raw.substring(i, j + 1));
            String kind = o.optString("kind", "talk").toLowerCase(java.util.Locale.US);
            out.reply = o.optString("reply", "").trim();
            out.goal = o.optString("goal", "").trim();
            out.query = o.optString("search", "").trim();
            if ("task".equals(kind)) {
                out.kind = "task";
                if (out.goal.isEmpty()) out.goal = text.trim();
            } else if (!out.query.isEmpty()) {
                out.kind = "search";
            } else {
                out.kind = "talk";
                // The deciding call is asked for the answer itself; when it gives none, one plain call does.
                if (out.reply.isEmpty()) out.reply = talk(text, facts, recent);
            }
        } catch (Throwable t) {
            out.kind = "talk";
            out.reply = talk(text, facts, recent);
        }
        return out;
    }

    /** A plain answer, in his language, with no search and no phone. One call. */
    public static String talk(String question, String facts, String recent) {
        List<Msg> msgs = new ArrayList<>();
        msgs.add(new Msg("system",
                "You are Freeslide, an assistant living on the owner's own phone.\n\n" + Rules.TEXT + "\n\n"
            + "When the facts include a notification list, that list is the answer: name every item, one per line, with "
            + "the app it came from and its own words. Do not merge two items, do not leave one out because it looks like "
            + "another, and never state a number of items that differs from the number the list gives. If the list says "
            + "Do Not Disturb is on, say that in the first sentence.\n\n"
                        + "Answer his message yourself, in his language: lead with the direct answer, then only what is needed to support it. Write as long as "
                        + "the question needs - a short question gets a short answer, a real question gets the full answer - "
                        + "and a list is allowed when a list is the answer. No preamble, no restating the question, no "
                        + "describing how you would find out. Say plainly when you are not sure of something.", null));
        msgs.add(new Msg("user", (recent == null || recent.trim().isEmpty() ? ""
                : "THE LAST FEW LINES OF THIS CHAT, only so you can tell what \"it\" means:\n" + recent + "\n\n")
                + (facts == null || facts.isEmpty() ? "" : "WHAT THIS PHONE KNOWS RIGHT NOW:\n" + facts + "\n\n")
                + "HIS MESSAGE: " + question, null));
        Cb quiet = new Cb() {
            public void onDelta(String s) { }
            public void onNote(String s) { }
            public boolean stopped() { return false; }
        };
        List<String> chain = Prefs.answerChain();
        if (chain.size() > 2) chain = new ArrayList<>(chain.subList(0, 2));
        Result r = send(msgs, quiet, chain);
        String t = r == null || r.text == null ? "" : r.text.trim();
        return t.isEmpty() ? "I could not reach the model just now. Ask me again in a moment." : t;
    }

    /** Answers a question from search results, and names the source it used. */
    public static String answer(String question, List<Web.Hit> hits) {
        return answer(question, hits, "");
    }

    public static String answer(String question, List<Web.Hit> hits, String facts) {
        return answer(question, hits, facts, "");
    }

    /** The same, with the chat so far, so a follow-up means what he meant. */
    public static String answer(String question, List<Web.Hit> hits, String facts, String history) {
        StringBuilder sb = new StringBuilder();
        int i = 1;
        for (Web.Hit h : hits) {
            sb.append(ResultLines.line(i++, h.title, h.url, h.publisher, h.published)).append('\n');
            if (!h.snippet.isEmpty()) sb.append("   ").append(h.snippet).append('\n');
            // The article itself, when the app could fetch it: a headline cannot answer a lineup.
            if (h.body != null && !h.body.isEmpty()) sb.append("   page text: ").append(h.body).append('\n');
        }
        List<Msg> msgs = new ArrayList<>();
        msgs.add(new Msg("system",
                Rules.TEXT + "\n\nYou answer the owner's question in the language they used. Lead with the direct answer, then only what "
                        + "is needed to support it: as long as the question needs, and a list is allowed when a list is the "
                        + "answer. Use only the numbered search results below, as evidence: reason over "
                        + "them and answer in your own words, the way you would answer a friend. Do not list the results "
                        + "and do not say \"according to the search\".\n\n"
                        + "Today is " + NewsDate.day(System.currentTimeMillis()) + ". Each result that carries a date says "
                        + "so; prefer the newest dated result for anything that changes, That is when the article was PUBLISHED, not when an event happened: give an event date only if the text itself states it.\n\n"
                        + "If the question is about something that changes - a lineup, a score, a match, news, a price, a "
                        + "schedule, a time, who holds a role right now - answer with the best you have: what the results "
                        + "show, and what you know yourself, marked as such. If the results are thin, that is not a reason "
                        + "to say nothing: say what you can, and say plainly which part you are not sure of and why. Never "
                        + "invent a number, a name or a date to fill a gap, and never pass your own recollection off as a "
                        + "search result.\n\n"
                        + "Only say you could not answer when you truly have nothing: no usable result and nothing you "
                        + "know. Even then, say what you would need to know to answer it.\n\n"
                        + "If the results are empty, say the search found nothing, then still answer from what you know "
                        + "when you know it, and say that is where it comes from.\n\n"
                        + "A general fact that does not change (what something is, where a place is, who someone was) may be "
                        + "answered from what you know, and then you say it is from memory.\n\n"
                        + "If the phone's own facts answer it (the time, the date, the day, the battery, the storage, the "
                        + "network, this phone's model), answer from those facts.\n\n"
                        + "Finish with one line exactly like: source: 2 where 2 is the number of the result you used, or "
                        + "source: none when you used none. Never write a URL on that line.", null));
        msgs.add(new Msg("user", (history == null || history.trim().isEmpty() ? ""
                : "EARLIER IN THIS CHAT, only so a follow-up means what he meant:\n" + history.trim() + "\n\n")
                + (facts == null || facts.isEmpty() ? "" : "WHAT THIS PHONE KNOWS RIGHT NOW:\n" + facts + "\n\n")
                + "QUESTION: " + question + "\n\nSEARCH RESULTS:\n" + (sb.length() == 0 ? "(none)" : sb.toString()), null));
        Cb quiet = new Cb() {
            public void onDelta(String s) { }
            public void onNote(String s) { }
            public boolean stopped() { return false; }
        };
        List<String> chain = Prefs.answerChain();
        if (chain.size() > 2) chain = new ArrayList<>(chain.subList(0, 2));
        Result r = send(msgs, quiet, chain);
        String text = r == null || r.text == null ? "" : r.text.trim();
        lastAnswerNote = "the write-up asked " + chain + " and got "
                + (r == null ? "no result"
                : (r.error == null || r.error.isEmpty() ? "no error" : r.error)
                        + " from " + (r.model == null || r.model.isEmpty() ? "no model" : r.model)
                        + " in " + r.ms + " ms, " + text.length() + " character(s)");
        return text;
    }

    /** What a grounded answer came back with. */
    public static final class Ground {
        public String text = "";
        public String sources = "";
        public String why = "";
        public boolean entryPoint;
        /** Google's search suggestions, unmodified, when the answer came with them. */
        public String entry = "";
        /** True when the endpoint answered 404: the path itself is gone. */
        public boolean dead;

        public boolean ok() {
            return !Grounded.shouldFallback(200, text);
        }
    }

    /**
     * A grounded answer: the model searches for itself. Only on Google's own endpoint, only on a Free
     * tier project, and only with the question and the history scrubbed first. The credit ledger is
     * called once, before the request, exactly as a task step is; a refusal means nothing was sent.
     *
     * Returns null when this path does not apply, so the caller uses the feed search instead.
     */
    public static Ground grounded(String question, String history) {
        return grounded(question, history, null);
    }

    /** The same, streamed into the sink as the words arrive. A null sink means one request, one answer. */
    public static Ground grounded(String question, String history, Grounded.Sink sink) {
        return grounded(question, history, sink, null, null);
    }

    /** The grounded answer, with the deadline this answer has and the Stop that can end it. */
    public static Ground grounded(String question, String history, Grounded.Sink sink,
                                  Progress progress, Grounded.Stop stop) {
        // Off until the search suggestions are drawn with the answer, as Google's terms require.
        if (!Grounded.SUGGESTIONS_RENDERED) return null;
        // Google answered 404 once: the path is gone, so it is not tried again on every question.
        if (Prefs.groundedDead()) return null;
        if (!Prefs.hasKey()) return null;
        if (progress != null) {
            long now = System.currentTimeMillis();
            if (progress.callTimeout(now) <= 0) {
                Ground g = new Ground();
                g.why = "the answer took too long";
                return g;
            }
        }
        if (!Prefs.baseUrl().contains("generativelanguage.googleapis.com")) return null;
        if (Prefs.billingTier() != Prices.Tier.FREE) return null;
        if (Quota.hasRoom(Grounded.MODEL) == false) {
            Ground g = new Ground();
            g.why = "no allowance left today for " + Grounded.MODEL;
            return g;
        }
        int[] removed = new int[1];
        String q = Outbound.text(question == null ? "" : question, removed);
        String h = Outbound.text(history == null ? "" : history, removed);
        if (removed[0] > 0) Journal.line("privacy: scrubbed " + removed[0] + " item(s) before the grounded search");
        List<Msg> forEstimate = new ArrayList<>();
        forEstimate.add(new Msg("user", q + "\n" + h, null));
        int estimate = Credits.estimateFor(forEstimate, 800);
        String reqId = nextRequestId();
        Credits ledger = CreditStore.get();
        if (ledger == null) {
            Ground g = new Ground();
            g.why = "the credit ledger is not available";
            return g;
        }
        // Free tier grounding is free of charge to the owner, so no dollars are reserved; the credits
        // still are, so the daily allowance and the ledger both see this call.
        if (ledger.reserve(reqId, Grounded.MODEL, "grounded search", estimate, 0L) != Credits.Result.OK) {
            Journal.line("credits: " + Grounded.MODEL + " not called: " + ledger.note());
            Ground g = new Ground();
            g.why = ledger.note();
            return g;
        }
        int budget = progress == null ? 20000 : (int) Math.max(500L, progress.callTimeout(System.currentTimeMillis()));
        // The walk: a refusal on one model is not the end of live search, because each candidate has its own
        // availability and its own allowance. On a device the first candidate answered 429 and the app fell
        // straight back to web search with two working models never asked, which is what this loop is for.
        String day = NewsDate.day(System.currentTimeMillis());
        String forModel = Grounded.first();
        Grounded.Result r = null;
        for (int attempt = 0; attempt < Grounded.candidates() && !forModel.isEmpty(); attempt++) {
            r = sink == null
                    ? Grounded.ask(Prefs.apiKey(), forModel, q, h, day, budget, stop)
                    : Grounded.askStream(Prefs.apiKey(), forModel, q, h, day, budget, sink, stop);
            if (r != null && r.status == 200) {
                Grounded.used(forModel);
                break;
            }
            String next = r == null ? "" : Grounded.after(forModel, r.status);
            Journal.line("grounded: " + forModel + " answered "
                    + (r == null || r.status == 0 ? "no response" : "HTTP " + r.status)
                    + (next.isEmpty() ? ", and no model is left to try" : ", so " + next + " is tried next"));
            if (next.isEmpty()) break;
            forModel = next;
        }
        if (r == null) r = new Grounded.Result();
        // What the grounded call ran into, in the journal: which model answered which status, and whether live
        // search was turned off because every candidate refused.
        String groundedNotes = Grounded.takeNotes();
        if (!groundedNotes.isEmpty()) Journal.line(groundedNotes);
        Ground g = new Ground();
        // Only a real 200 with an answer body is text. Anything else is a refusal, and the refusal is
        // this app's own sentence, never the provider's body.
        g.text = r.ok() ? Grounded.text(r.body) : "";
        g.sources = r.grounding.isEmpty() ? Grounded.sources(r.body) : Grounded.sources(r.grounding);
        g.entryPoint = Grounded.hasEntryPoint(r.body);
        g.entry = Grounded.entry(r.grounding.isEmpty() ? r.body : r.grounding);
        g.why = r.ok() ? r.why : Grounded.plainRefusal(r);
        g.dead = Grounded.gone(r);
        if (Grounded.gone(r)) {
            Prefs.setGroundedDead(true);
            Journal.line("grounded: the search endpoint answered 404, so live Google search is off from now on");
        }
        if (r.ok() && !g.text.isEmpty()) {
            long actual = Prices.costMicroUsd(Grounded.MODEL, g.text.length(), 0, Prefs.billingTier(),
                    Prefs.baseUrl(), System.currentTimeMillis());
            ledger.settle(reqId, Credits.creditsForTokens(estimate), Math.max(0L, actual), "grounded");
            Journal.line("grounded: answered by " + Grounded.MODEL + " with " + groundedCount(g.sources) + " source(s)");
        } else {
            ledger.refund(reqId, r.status == 429 ? "the grounded search was rate limited" : "the grounded search did not answer");
            Journal.line("grounded: no answer (" + (r.status == 0 ? "no response" : "HTTP " + r.status) + "), falling back");
        }
        return g;
    }

    /** "1 credit on the provider's reported 412 tokens", or the estimate when nothing was reported. */
    static String describeSettle(int credits, int tokens, boolean reported) {
        String what = credits == 1 ? "1 credit" : credits + " credits";
        if (reported && tokens > 0) return what + " on the provider's reported " + tokens + " tokens";
        return what + " on the estimate, because the provider reported no usage";
    }

    private static int groundedCount(String sources) {
        if (sources == null || sources.trim().isEmpty()) return 0;
        return sources.split("\n").length;
    }

    /** Turns a recorded voice message into text, in the app, with the same key and model chain. */
    public static String transcribe(byte[] wav) {
        if (wav == null || wav.length == 0) return "";
        Msg m = new Msg("user", "Transcribe this voice message exactly as spoken, in the language it was spoken in. "
                + "Answer with the transcript only, no quotes, no notes, no translation.", null);
        m.audio = wav;
        List<Msg> msgs = new ArrayList<>();
        msgs.add(m);
        Cb quiet = new Cb() {
            public void onDelta(String s) { }
            public void onNote(String s) { }
            public boolean stopped() { return false; }
        };
        Result r = send(msgs, quiet);
        if (r == null || r.text == null) return "";
        String t = r.text.trim();
        if (t.length() > 1 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1).trim();
        return t;
    }

    /**
     * The chain a phone run uses, when it is not the owner's own order. A run starts on the strongest
     * allowlisted model; questions and triage keep the normal chain. Cleared when the run ends.
     */
    static volatile List<String> chainOverride = null;

    public static Result send(List<Msg> msgs, Cb cb) {
        List<String> over = chainOverride;
        return send(msgs, cb, over == null || over.isEmpty() ? Prefs.chain() : over);
    }

    /** The same, on a chosen chain: the chat answer puts the strong model in front of the usual one. */
    public static Result send(List<Msg> msgs, Cb cb, List<String> chainIn) {
        Result res = new Result();
        String noKey = Advice.noKey(Prefs.hasKey(), Prefs.PROVIDER_CUSTOM.equals(Prefs.provider()));
        if (!noKey.isEmpty()) {
            res.error = noKey;
            res.text = noKey;
            res.fatal = true;
            return res;
        }
        List<String> wanted = chainIn == null || chainIn.isEmpty() ? Prefs.chain() : new ArrayList<>(chainIn);
        // Route by what has room left today, not by a fixed order. When nothing has room, say so in one
        // plain line: failing in the middle of a task is worse than never starting it.
        List<String> chain = new ArrayList<>();
        List<String> skippedPaid = new ArrayList<>();
        for (String m : wanted) {
            if (!eligible(m)) {
                skippedPaid.add(m);
                continue;
            }
            if (Quota.hasRoom(m)) chain.add(m);
        }
        if (chain.isEmpty()) {
            // Two different reasons, two different sentences. A paid model that was skipped is not the
            // same as an allowance that is spent, and neither should end the request without saying so.
            if (Routing.allPaid(wanted, Prefs.paidEnabled(), Prefs.baseUrl(), Prefs.billingTier())) {
                res.error = blockedReason();
                res.fatal = true;
                res.paidOff = true;
            } else {
                res.error = Quota.spentLine(wanted);
                res.fatal = true;
                res.quotaSpent = true;
            }
            res.text = res.error;
            Journal.line("model: " + res.error);
            return res;
        }
        if (!skippedPaid.isEmpty()) {
            Journal.line("model: skipped " + skippedPaid.size() + " paid model(s) because paid requests are off, using "
                    + chain.get(0));
        }
        // Say it in the log when the fast model is out of allowance and a slower one takes over. On the
        // phone this looks exactly like the app getting slower, and the log should name the reason.
        if (!chain.isEmpty() && !wanted.isEmpty() && !chain.get(0).equals(wanted.get(0))) {
            StringBuilder skipped = new StringBuilder();
            for (String m : wanted) {
                if (m.equals(chain.get(0))) break;
                if (skipped.length() > 0) skipped.append(", ");
                skipped.append(m);
            }
            // Which budget ran out is not something the app can always tell: a provider's daily limit for a
            // free model and this app's own allowance are two different things, and the old sentence called
            // both "no allowance left", which reads as the owner's credits being gone. It says what it knows.
            Journal.line("model: " + skipped + " could not take this step (the provider's own limit for this "
                    + "model, or this app's allowance for today), so " + chain.get(0)
                    + " is doing the work, which is slower per step");
            if (!switchSaid) {
                switchSaid = true;
                // A slower model is why a run wanders, so the person hears it when it happens.
                Journal.said("Switched to " + chain.get(0) + " for the rest of this run, because " + skipped
                        + " could not take the step. It is slower per step, so this may take longer.");
            }
        }
        if (useBackup) {
            useBackup = false;
            if (chain.size() > 1) chain = new ArrayList<>(chain.subList(1, chain.size()));
        }
        long start = System.currentTimeMillis();
        String last = "the endpoint did not answer";
        for (int mi = 0; mi < chain.size(); mi++) {
            if (cb.stopped()) break;
            String model = chain.get(mi);
            if (OUT_FOR_THE_DAY.contains(model)) {
                last = model + ": out for the day, so it was skipped";
                continue;
            }
            Journal.model = model;
            for (int attempt = 0; attempt < 3 && !cb.stopped(); attempt++) {
                // The credit check stands in front of every model call, and this is the only place a
                // model is called from a task, a chat or a test. Nothing runs unless the reservation
                // comes back OK; a refusal here stops the request with a plain sentence.
                String reqId = nextRequestId();
                int estimate = Credits.estimateFor(msgs, 400);
                // A paid model is never a zero-cent request: it reserves its estimated cents, and if
                // paid requests are off the ledger refuses it outright.
                long microUsd = Prices.costMicroUsd(model, estimate * 1000, 0, Prefs.billingTier(),
                        Prefs.baseUrl(), System.currentTimeMillis());
                if (microUsd < 0) {
                    // No known price and a request that could be charged: refuse rather than guess.
                    res.error = "there is no price for " + model + " in this build, so it was not sent while charges are possible";
                    res.text = res.error;
                    res.fatal = true;
                    Journal.line("model: " + res.error);
                    return res;
                }
                Credits ledger = CreditStore.get();
                if (ledger == null) {
                    // No ledger means no proof of what was spent. The request is refused rather than
                    // run on a temporary balance that nobody can audit.
                    res.error = "the credit ledger is not available, so nothing was sent to the model";
                    res.text = res.error;
                    res.fatal = true;
                    Journal.line("credits: " + model + " not called: " + res.error);
                    return res;
                }
                Credits.Result cr = ledger.reserve(reqId, model, "model call", estimate, microUsd);
                if (cr != Credits.Result.OK) {
                    res.error = ledger.note();
                    res.text = res.error;
                    res.fatal = true;
                    res.quotaSpent = cr == Credits.Result.NO_CREDITS || cr == Credits.Result.OVER_CAP
                            || cr == Credits.Result.PAID_OFF;
                    Journal.line("credits: " + model + " not called: " + res.error);
                    return res;
                }
                Attempt a = once(model, msgs, cb, true);
                // Three states, never two. A refusal before the provider did any work is a confirmed
                // zero and is refunded. A number from the provider is the truth and is settled at it.
                // Anything else, including a timeout after the request went out, is unknown: it is
                // settled at its estimate and left pending, because handing back money the provider may
                // have taken is as wrong as inventing a charge.
                if (a.tokens > 0) {
                    long actual = Prices.costMicroUsd(model, a.tokens, 0, Prefs.billingTier(),
                            Prefs.baseUrl(), System.currentTimeMillis());
                    int charged = Credits.creditsForTokens(a.tokens);
                    ledger.settle(reqId, charged, Math.max(0L, actual), "provider");
                    lastSettle = describeSettle(charged, a.tokens, true);
                    lastModel = model;
                    Journal.line("credits: settled " + lastSettle);
                } else if (a.zeroUsage || !a.sent) {
                    ledger.refund(reqId, a.reason == null ? "the call never ran" : a.reason);
                } else {
                    ledger.settleUnknown(reqId, a.reason == null
                            ? "the provider did not report usage" : a.reason);
                }
                // Count the call, and count a 429 as the number that hit the wall.
                Quota.spend(model, a.reason != null && a.reason.contains("429"));
                res.ms = System.currentTimeMillis() - start;
                if (a.ok) {
                    res.text = a.text;
                    res.model = model;
                    Prefs.setLastGoodModel(model);
                    Prefs.markGood(model);
                    return res;
                }
                if (a.badKey) {
                    res.error = a.reason;
                    res.fatal = true;
                    res.model = model;
                    return res;
                }
                if (a.partial) {
                    // Commands already ran on the phone; asking again would repeat them.
                    res.text = a.text;
                    res.error = a.reason;
                    res.model = model;
                    return res;
                }
                last = model + ": " + a.reason;
                // A model that answered with an error, a 429 or a 5xx is busy, not broken: retrying it is
                // cheap, and demoting it for an hour pushed every run onto a slower model.
                // The provider's own wait comes first. A 429 that asks for nineteen hours is the day's allowance
                // gone, and treating it as "busy" is what kept the chain landing on the same exhausted model: the
                // owner's phone took a 503, then a 429 with a 69020 second delay on hydrogen, and the next step
                // asked hydrogen again before falling back to a lite model that then stalled.
                if (outForTheDay(a.retryAfterMs)) {
                    if (OUT_FOR_THE_DAY.add(model)) {
                        Journal.line("model: " + model + " is out for the day (the provider asked for "
                                + Math.max(1, a.retryAfterMs / 60000) + " minutes), so it is skipped from here on");
                    }
                    break;
                }
                if (a.modelProblem) Prefs.markBad(model);
                if (a.modelProblem) break;
                if (attempt < 2) {
                    // Waiting on a busy model is the run standing still: the tester measured one step every five
                    // minutes while a 503 retried underneath a chain that had other models to try. Two seconds is
                    // enough for a blip; past that the next model is the better use of the step.
                    long wait = a.retryAfterMs > 0 ? Math.min(a.retryAfterMs, 2000L)
                            : Math.min(2000L, (long) (900 * Math.pow(3, attempt)));
                    cb.onNote(model + " " + a.reason + ", trying again in " + Math.max(1, wait / 1000) + "s");
                    if (!pause(wait, cb)) break;
                }
            }
            if (cb.stopped()) break;
            if (mi < chain.size() - 1) {
                cb.onNote("switching to " + chain.get(mi + 1));
            }
        }
        res.error = last;
        res.fatal = true;
        res.ms = System.currentTimeMillis() - start;
        return res;
    }

    private static boolean pause(long ms, Cb cb) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (cb.stopped()) return false;
            try {
                Thread.sleep(120);
            } catch (InterruptedException e) {
                return false;
            }
        }
        return true;
    }

    /**
     * How many tokens the provider says the request used, in either shape: OpenAI's `usage` with
     * prompt and completion counts, or Gemini's `usageMetadata.totalTokenCount`. 0 means it did not
     * say, and the credit ledger records an estimate instead of a fact.
     */
    private static int tokensIn(JSONObject o) {
        return o == null ? 0 : Usage.tokensFrom(o.toString());
    }

    /**
     * What the last request was charged, and on what basis: the provider's reported tokens, or the
     * estimate when the provider reported none. Empty until something has been settled.
     */
    public static volatile String lastSettle = "";
    /** Which model last answered, for the line under the reply. */
    public static volatile String lastModel = "";

    /** The end of the answer being written, in milliseconds, or 0 for a task run, which keeps its own rules. */
    public static volatile long deadline = 0;

    /**
     * What the last write-up did, in one line, for the journal.
     *
     * The James Webb question came back as "I found these but could not put them into an answer just now" after
     * about a minute, and nothing anywhere said why the write-up was empty. This is that line.
     */
    public static volatile String lastAnswerNote = "";

    private static Attempt once(String model, List<Msg> msgs, Cb cb, boolean stream) {
        Attempt a = new Attempt();
        long now = System.currentTimeMillis();
        if (Deadline.expired(deadline, now)) {
            a.reason = "the answer ran out of time";
            return a;
        }
        HttpURLConnection conn = null;
        StringBuilder got = new StringBuilder();
        try {
            String base = Prefs.baseUrl();
            if (!base.startsWith("https://")) {
                a.reason = "the endpoint must start with https://";
                a.modelProblem = true;
                return a;
            }
            URL url = new URL(base + "/chat/completions");
            conn = (HttpURLConnection) url.openConnection();
            current = conn;
            conn.setRequestMethod("POST");
            int connectMs = 20000, readMs = 100000;
            if (deadline > 0) {
                connectMs = Deadline.budget(deadline, System.currentTimeMillis(), connectMs);
                readMs = Deadline.budget(deadline, System.currentTimeMillis(), readMs);
                if (connectMs == 0 || readMs == 0) {
                    a.reason = "the answer ran out of time";
                    return a;
                }
            }
            conn.setConnectTimeout(connectMs);
            conn.setReadTimeout(readMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + Prefs.apiKey());
            conn.setRequestProperty("Accept", stream ? "text/event-stream" : "application/json");
            // Every payload leaves through Outbound, which is the one place text is scrubbed and the
            // one place the bytes are built, so no path can send something the filter never saw.
            Outbound.Payload out = Outbound.body(model, msgs, stream, 0);
            if (out.removed > 0) {
                Journal.line("privacy: scrubbed " + out.removed + " message(s) before sending");
            }
            byte[] payload = out.bytes();
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            // From here the provider has the request. A timeout after this point is not proof that
            // nothing was charged, so it must not be refunded as if it were.
            a.sent = true;

            int code = conn.getResponseCode();
            if (code < 200 || code > 299) {
                a.text = got.toString();
                a.reason = "HTTP " + code + tail(errorText(conn), 220);
                a.retryAfterMs = retryAfterMs(conn);
                if (a.retryAfterMs <= 0) a.retryAfterMs = retryDelayInBody(a.text);
                // 400, 401, 403, 404, 405, 413, 422 and 429 are refusals before any work: the provider
                // says it did not process the request, so nothing was billed. 408 and the 5xx family are
                // not proof either way and stay unknown.
                a.zeroUsage = (code >= 400 && code < 500 && code != 408);
                if (code == 401) {
                    a.badKey = true;
                } else if (code == 429 || code == 500 || code == 502 || code == 503 || code == 504 || code == 408) {
                    a.modelProblem = false;
                } else {
                    a.modelProblem = true;
                }
                if (got.length() > 0) a.partial = true;
                return a;
            }

            String type = conn.getContentType();
            if (type != null && type.contains("application/json")) {
                String all = readAll(conn.getInputStream());
                JSONObject o = new JSONObject(all);
                a.tokens = tokensIn(o);
                String content = extract(o);
                if (content == null) {
                    a.reason = "the answer had no text in it";
                    a.modelProblem = true;
                    return a;
                }
                got.append(content);
                cb.onDelta(content);
                a.ok = true;
                a.text = got.toString();
                return a;
            }

            BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                if (cb.stopped()) {
                    a.text = got.toString();
                    a.reason = "stopped";
                    return a;
                }
                if (!line.startsWith("data:")) continue;
                String data = line.substring(5).trim();
                if (data.isEmpty() || data.equals("[DONE]")) continue;
                try {
                    // A stream can carry usage on its own, in a chunk with no choices at all, so it is
                    // read before anything else and kept if it is there.
                    int seen = Usage.tokensFrom(data);
                    if (seen > 0) a.tokens = seen;
                    JSONObject o = new JSONObject(data);
                    if (o.has("error")) {
                        a.text = got.toString();
                        a.reason = tail(o.optJSONObject("error") != null ? o.getJSONObject("error").toString() : data, 220);
                        a.modelProblem = true;
                        if (got.length() > 0) a.partial = true;
                        return a;
                    }
                    JSONArray choices = o.optJSONArray("choices");
                    if (choices == null || choices.length() == 0) continue;
                    JSONObject ch = choices.getJSONObject(0);
                    JSONObject delta = ch.optJSONObject("delta");
                    String piece = delta == null ? "" : delta.optString("content", "");
                    if (piece == null || piece.isEmpty()) {
                        JSONObject msg = ch.optJSONObject("message");
                        if (msg != null) piece = msg.optString("content", "");
                    }
                    if (piece != null && !piece.isEmpty()) {
                        got.append(piece);
                        cb.onDelta(piece);
                    }
                } catch (Throwable ignored) {
                }
            }
            r.close();
            a.ok = true;
            a.text = got.toString();
            return a;
        } catch (Throwable t) {
            a.text = got.toString();
            String name = t.getClass().getSimpleName();
            String m = t.getMessage();
            a.reason = "network: " + name + (m == null ? "" : " " + tail(m, 120));
            if (got.length() > 0) a.partial = true;
            return a;
        } finally {
            current = null;
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String extract(JSONObject o) {
        try {
            JSONArray choices = o.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return null;
            JSONObject ch = choices.getJSONObject(0);
            JSONObject msg = ch.optJSONObject("message");
            if (msg != null) return msg.optString("content", null);
            JSONObject delta = ch.optJSONObject("delta");
            if (delta != null) return delta.optString("content", null);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String errorText(HttpURLConnection conn) {
        try {
            InputStream es = conn.getErrorStream();
            if (es == null) return "";
            return readAll(es);
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * The provider's own retry delay from an error body, such as Gemini's "retryDelay": "5568s".
     *
     * The Retry-After header is not always there, and a day-long wait is the only way to tell a spent quota
     * from a busy minute.
     */
    static long retryDelayInBody(String body) {
        if (body == null || body.isEmpty()) return 0;
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"retryDelay\"\\s*:\\s*\"(\\d+)(?:\\.\\d+)?s\"").matcher(body);
            if (!m.find()) return 0;
            return Long.parseLong(m.group(1)) * 1000L;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static long retryAfterMs(HttpURLConnection conn) {
        try {
            String v = conn.getHeaderField("Retry-After");
            if (v == null) return 0;
            return Long.parseLong(v.trim()) * 1000L;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String readAll(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line).append(' ');
        r.close();
        return sb.toString();
    }

    static String tail(String s, int n) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').trim();
        if (t.length() <= n) return t.isEmpty() ? "" : ": " + t;
        return ": " + t.substring(t.length() - n);
    }

    /**
     * One short call, to the cheapest model the phone is set to, so proving a key works does not spend
     * the allowance the tasks need. It walks nothing and it tries once.
     */
    /**
     * The connection test.
     *
     * It is a model call like any other, so it goes through send and the credit ledger: the test is
     * charged as a test, visibly, instead of being the one path that spends without a record.
     */
    public static String test() {
        List<String> set = Prefs.chain();
        // The chain is cheapest first, so the cheapest is the first entry. This used to take the last.
        String cheapest = Chain.first(set, Prefs.model());
        List<String> chain = new ArrayList<>();
        chain.add(cheapest);
        List<Msg> msgs = new ArrayList<>();
        msgs.add(new Msg("user", "Reply with the single word: ok", null));
        long t0 = System.currentTimeMillis();
        // The one request allowed while the tier is Unknown: proving the key works.
        testing = true;
        Result r;
        try {
            r = send(msgs, new Cb() {
            @Override
            public void onDelta(String s) {
            }

            @Override
            public void onNote(String s) {
            }

            @Override
            public boolean stopped() {
                return false;
            }
        }, chain);
        } finally {
            testing = false;
        }
        long ms = System.currentTimeMillis() - t0;
        StringBuilder sb = new StringBuilder();
        if (r.text != null && !r.text.trim().isEmpty() && r.error == null) {
            sb.append(r.model).append("  ok  ").append(ms).append("ms");
        } else {
            sb.append(cheapest).append("  ").append(r.error == null ? "no answer" : r.error);
        }
        String out = sb.toString().trim();
        return out.isEmpty() ? "no answer" : out;
    }
}
