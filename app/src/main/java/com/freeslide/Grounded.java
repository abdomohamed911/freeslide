package com.freeslide;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * A grounded answer: one native Gemini call with Google Search switched on, so the model searches and
 * reads for itself instead of the app scraping feeds and handing it two pages.
 *
 * The app writes the request body itself, in this file, so the escaping and the shape can be tested
 * without a phone or a key. Nothing here holds a colour, a key or a default model name from anywhere
 * but this class.
 *
 * Android-free on purpose: plain Java and HttpURLConnection, like Web.
 */
public final class Grounded {

    /** The model the owner named for this path. */
    public static final String MODEL = "gemini-2.5-flash-lite";

    /**
     * The models the grounded call may use, in order, and which of them have answered 404.
     *
     * One hardcoded name answered 404 on a device whose key works for every other model in the app, and a 404 was
     * read as "live Google search is off from now on" for the rest of the session. A 404 is one model being
     * unavailable to this key, so the next candidate is tried and the status of each is written down.
     */
    private static final String[] CANDIDATES = {"gemini-3.5-flash-lite", "gemini-2.5-flash-lite", "gemini-2.5-flash"};
    private static final java.util.Set<String> NOT_FOUND = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<String>());
    private static volatile String using = "";

    /** The model that last answered, so the next question starts where the walk ended. */
    static void used(String model) {
        if (model != null && !model.isEmpty() && !NOT_FOUND.contains(model)) using = model;
    }

    /** The model to call: the first candidate that has not answered 404 in this session. */
    static String model() {
        String u = using;
        if (u != null && !u.isEmpty() && !NOT_FOUND.contains(u)) return u;
        for (String m : CANDIDATES) {
            if (!NOT_FOUND.contains(m)) {
                using = m;
                return m;
            }
        }
        return MODEL;
    }

    /** A 404 from one model: the next one is tried, and the journal says which answered what. */
    static void notFound(String model, int status) {
        NOT_FOUND.add(model);
        String next = "";
        for (String m : CANDIDATES) {
            if (!NOT_FOUND.contains(m)) {
                next = m;
                break;
            }
        }
        using = next;
        note("grounded: " + model + " answered " + status
                + (next.isEmpty() ? ", and no candidate is left, so live search is off" : ", so " + next + " is tried next"));
    }
    /** The first candidate to try for a new question. */
    public static String first() {
        return CANDIDATES[0];
    }

    /**
     * The model to try after this one refused, or "" when there is nothing left to try.
     *
     * A 404 is one model being unavailable to this key. A 429 is this model's own allowance being spent, and
     * each model has its own: on a device the first candidate answered 429 and the walk stopped there, so two
     * working models were never asked. A dropped connection or a server error is worth one more try on the next
     * model too. Anything else - a 400, a 403 - is this request being wrong, and asking another model the same
     * wrong question only spends more of his allowance.
     */
    public static String after(String model, int status) {
        if (!retryable(status)) return "";
        int i = indexOf(model);
        if (i < 0) return "";
        return i + 1 < CANDIDATES.length ? CANDIDATES[i + 1] : "";
    }

    /** True when another model is worth trying after this status. */
    public static boolean retryable(int status) {
        return status == 404 || status == 429 || status == 0 || status >= 500;
    }

    private static int indexOf(String model) {
        if (model == null) return -1;
        for (int i = 0; i < CANDIDATES.length; i++) {
            if (CANDIDATES[i].equals(model)) return i;
        }
        return -1;
    }

    /** How many models the walk may try. */
    public static int candidates() {
        return CANDIDATES.length;
    }

    /** Lines for the journal, kept here because this class is plain Java and cannot write to it itself. */
    private static final java.util.List<String> NOTES = java.util.Collections.synchronizedList(new java.util.ArrayList<String>());

    private static void note(String line) {
        if (line == null || line.trim().isEmpty()) return;
        NOTES.add(line);
        while (NOTES.size() > 20) NOTES.remove(0);
    }

    /** What happened on this path since the last call, for whoever can write to the journal. */
    public static String takeNotes() {
        synchronized (NOTES) {
            if (NOTES.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (String s : NOTES) sb.append(s).append('\n');
            NOTES.clear();
            return sb.toString().trim();
        }
    }

    /** Google's own endpoint, the only one this path may talk to. */
    public static final String ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/";
    /**
     * Whether this app draws Google's search suggestions with a grounded answer.
     *
     * Google's Gemini API terms, "Grounding with Google Search", say a grounded result may only be
     * displayed together with its associated Search Suggestions, up to five, and that neither may be
     * modified. This app does not draw them yet, so the grounded path is switched off here and the
     * question goes down the feed path instead. Turning this on without drawing the suggestions would
     * display grounded results without them, which the terms do not allow.
     */
    public static final boolean SUGGESTIONS_RENDERED = true;

    /** How much of the chat goes with the question. The last ten messages, capped. */
    public static final int MAX_HISTORY = 4000;

    /** Tests point this at a local socket; the app never sets it. */
    public static volatile String endpointOverride = "";

    private static String endpoint() {
        return endpointOverride == null || endpointOverride.isEmpty() ? ENDPOINT : endpointOverride;
    }

    private Grounded() {
    }

    /** Something that can be stopped from the chat: Stop, or the deadline. */
    public interface Stop {
        boolean stopped();
    }

    /** One call's outcome: the HTTP status, the raw body, and a plain reason when there is one. */
    public static final class Result {
        public int status;
        public String body = "";
        public String why = "";
        /** The streamed grounding lines, when the answer came back streamed. */
        public String grounding = "";

        public boolean ok() {
            return status == 200 && body != null && !body.trim().isEmpty() && !isError(body);
        }
    }

    /** A JSON string literal for this text, quotes included. */
    public static String quote(String s) {
        if (s == null) return "\"\"";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(java.util.Locale.US, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    /** The instruction: today, the owner's language, the direct answer first, dates, history, doubts. */
    static String instruction(String today) {
        return "You are Freeslide, an assistant living on the owner's own phone, and you are talking to him "
                + "in a chat. Today is " + today + ".\n\n" + Rules.TEXT + "\n\n"
                + "Answer like a capable chat assistant, in the language he "
                + "used: lead with the direct answer in the first sentence, then only what is needed to "
                + "support it. Use Google Search for anything that can change - a match, a result, a score, a "
                + "lineup, a price, a schedule, a role, the news - and give the newest result you find with its "
                + "exact date. Read the pages rather than the headlines. Follow the conversation: when he asks a "
                + "follow-up, use the earlier messages to know what he means. Write as long as the question "
                + "needs: a short question gets a short answer, a real question gets the full answer, and a list "
                + "is allowed when a list is the answer. Say plainly which part is unconfirmed, and never invent "
                + "a number, a name or a date to fill a gap.";
    }

    /**
     * The request body: system instruction, one user turn with the history and the question, and the
     * Google Search tool. Built by hand so the escaping is this app's, not a library's.
     */
    public static String body(String question, String history, String today) {
        String q = question == null ? "" : question.trim();
        String h = history == null ? "" : history.trim();
        if (h.length() > MAX_HISTORY) h = h.substring(h.length() - MAX_HISTORY);
        StringBuilder user = new StringBuilder();
        if (!h.isEmpty()) user.append("Earlier in this chat:\n").append(h).append("\n\n");
        user.append("Question: ").append(q);
        return "{"
                + "\"system_instruction\":{\"parts\":[{\"text\":" + quote(instruction(today)) + "}]},"
                + "\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":" + quote(user.toString()) + "}]}],"
                + "\"tools\":[{\"google_search\":{}}]"
                + "}";
    }

    /**
     * Whether this body is an error object rather than an answer.
     *
     * A provider error is JSON with an "error" object, and it must never reach the chat: not the whole
     * body, not its message field, not a fragment of it. This is the check that keeps it out.
     */
    public static boolean isError(String json) {
        if (json == null) return false;
        String head = json.length() > 400 ? json.substring(0, 400) : json;
        if (head.contains("\"error\"")) return true;
        return head.contains("\"code\"") && head.contains("\"message\"") && !head.contains("\"candidates\"");
    }

    /**
     * The sentence the owner sees when the search did not answer. It never carries the provider's
     * words: a status is enough to say what happened, and the body is not the owner's business.
     */
    public static String plainRefusal(Result r) {
        int s = r == null ? 0 : r.status;
        if (s == 404) return "live Google search unavailable";
        if (s == 403) return "the Google search was refused for this key";
        if (s == 429) return "the Google search allowance is spent for now";
        if (s == 0) return "the Google search did not answer in time";
        if (s >= 500) return "the Google search failed on its side";
        return "the Google search did not answer";
    }

    /** A 404 means the path itself is gone, not that this one question failed. */
    public static boolean gone(Result r) {
        return r != null && r.status == 404;
    }

    /** Whether the answer has to fall back to the old path: a refusal, an error, or no text at all. */
    public static boolean shouldFallback(int status, String text) {
        if (status == 429) return true;
        if (status < 200 || status >= 300) return true;
        return text == null || text.trim().isEmpty();
    }

    /** Every string value for a key, in order, with the escapes decoded. */
    static List<String> strings(String json, String key) {
        List<String> out = new ArrayList<>();
        if (json == null || key == null) return out;
        String needle = "\"" + key + "\"";
        int at = 0;
        while (true) {
            int k = json.indexOf(needle, at);
            if (k < 0) break;
            int i = k + needle.length();
            while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
            if (i >= json.length() || json.charAt(i) != ':') {
                at = i;
                continue;
            }
            i++;
            while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
            if (i >= json.length() || json.charAt(i) != '"') {
                at = i;
                continue;
            }
            StringBuilder sb = new StringBuilder();
            i++;
            while (i < json.length()) {
                char c = json.charAt(i);
                if (c == '\\' && i + 1 < json.length()) {
                    char n = json.charAt(i + 1);
                    switch (n) {
                        case 'n': sb.append('\n'); i += 2; break;
                        case 't': sb.append('\t'); i += 2; break;
                        case 'r': sb.append('\r'); i += 2; break;
                        case 'b': sb.append('\b'); i += 2; break;
                        case 'f': sb.append('\f'); i += 2; break;
                        case '"': sb.append('"'); i += 2; break;
                        case '\\': sb.append('\\'); i += 2; break;
                        case '/': sb.append('/'); i += 2; break;
                        case 'u':
                            if (i + 5 < json.length()) {
                                try {
                                    sb.append((char) Integer.parseInt(json.substring(i + 2, i + 6), 16));
                                } catch (Throwable ignored) {
                                }
                                i += 6;
                            } else {
                                i = json.length();
                            }
                            break;
                        default:
                            sb.append(n);
                            i += 2;
                    }
                    continue;
                }
                if (c == '"') {
                    i++;
                    break;
                }
                sb.append(c);
                i++;
            }
            out.add(sb.toString());
            at = i;
        }
        return out;
    }

    /**
     * Google's search suggestions for this answer, exactly as it sent them: the renderedContent string
     * from groundingMetadata.searchEntryPoint. It is drawn unmodified, because the terms require it.
     */
    public static String entry(String json) {
        List<String> all = strings(json, "renderedContent");
        return all.isEmpty() ? "" : all.get(0);
    }

    /** The answer: every text part of the first candidate, joined in order. */
    public static String text(String json) {
        if (isError(json)) return "";
        List<String> parts = strings(json, "text");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(p.trim());
        }
        return sb.toString();
    }

    /**
     * The sources Google grounded the answer in: one "title - uri" line each, from
     * candidates[0].groundingMetadata.groundingChunks[].web. A chunk with no web object is skipped.
     */
    public static String sources(String json) {
        if (json == null || isError(json)) return "";
        int at = json.indexOf("\"groundingChunks\"");
        if (at < 0) return "";
        String tail = json.substring(at);
        List<String> titles = strings(tail, "title");
        List<String> uris = strings(tail, "uri");
        StringBuilder sb = new StringBuilder();
        int n = Math.min(titles.size(), uris.size());
        for (int i = 0; i < n && i < 5; i++) {
            String t = titles.get(i).trim();
            String u = uris.get(i).trim();
            if (u.isEmpty() || !u.startsWith("http")) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(t.isEmpty() ? u : t + " - " + u);
        }
        return sb.toString();
    }

    /** Whether Google sent a search entry point, which its terms ask to be shown when present. */
    public static boolean hasEntryPoint(String json) {
        return json != null && json.contains("\"searchEntryPoint\"");
    }

    /** Where the words go as they arrive. */
    public interface Sink {
        void onText(String soFar);
    }

    /**
     * The same call, streamed: the model answers as it reads, and every fragment is handed to the sink
     * so the chat can draw the words as they come instead of waiting for the last one.
     *
     * The endpoint takes ?alt=sse and sends "data: {json}" lines, each a GenerateContentResponse with
     * its own text part. The answer is the parts in order, which is the same text the one-shot call
     * would have returned.
     */
    public static Result askStream(String key, String question, String history, String today, Sink sink) {
        return askStream(key, question, history, today, 20000, sink, null);
    }

    /** The streamed call, with its own time budget and the same way to stop it. */
    public static Result askStream(String key, String question, String history, String today,
                                   int timeoutMs, Sink sink, Stop stop) {
        return askStream(key, model(), question, history, today, timeoutMs, sink, stop);
    }

    /** The streamed call on a named model. */
    public static Result askStream(String key, String forModel, String question, String history, String today,
                                   int timeoutMs, Sink sink, Stop stop) {
        Result r = new Result();
        if (key == null || key.trim().isEmpty()) {
            r.why = "no key";
            return r;
        }
        HttpURLConnection conn = null;
        StringBuilder all = new StringBuilder();
        StringBuilder grounding = new StringBuilder();
        try {
            String url = endpoint() + forModel + ":streamGenerateContent?alt=sse";
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            int budget = Math.max(500, timeoutMs);
            conn.setConnectTimeout(Math.min(15000, budget));
            conn.setReadTimeout(budget);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("x-goog-api-key", key.trim());
            byte[] out = body(question, history, today).getBytes("UTF-8");
            conn.setFixedLengthStreamingMode(out.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(out);
            }
            r.status = conn.getResponseCode();
            if (r.status != 200) {
                InputStream err = conn.getErrorStream();
                if (err != null) r.body = read(err);
                if (r.status == 404) notFound(forModel, 404);
                r.why = r.status == 429 ? "the live search allowance is spent for now"
                        : "the search call was refused (" + r.status + ")";
                note("grounded: " + forModel + " answered HTTP " + r.status + " (streamed call)");
                return r;
            }
            java.io.BufferedReader in = new java.io.BufferedReader(
                    new java.io.InputStreamReader(conn.getInputStream(), "UTF-8"));
            String line;
            while ((line = in.readLine()) != null) {
                if (stop != null && stop.stopped()) {
                    r.why = "stopped";
                    break;
                }
                String data = sseData(line);
                if (data == null) continue;
                if (data.equals("[DONE]")) break;
                if (isError(data)) {
                    // An error inside the stream is not an answer: stop, keep the words already drawn out
                    // of the stored text, and let the caller show its own sentence.
                    r.why = "the provider sent an error in the stream";
                    all.setLength(0);
                    break;
                }
                String piece = text(data);
                if (!piece.isEmpty()) {
                    if (all.length() > 0) all.append('\n');
                    all.append(piece);
                    if (sink != null) sink.onText(all.toString());
                }
                if (data.contains("groundingChunks")) grounding.append(data).append('\n');
            }
            in.close();
            r.body = all.toString();
            if (grounding.length() > 0) r.grounding = grounding.toString();
        } catch (Throwable t) {
            r.status = r.status == 0 ? 0 : r.status;
            r.why = t.getClass().getSimpleName();
        } finally {
            if (conn != null) conn.disconnect();
        }
        return r;
    }

    /** The JSON after "data:" on one SSE line, or null for a line that is not a data line. */
    public static String sseData(String line) {
        if (line == null) return null;
        String s = line.trim();
        if (!s.startsWith("data:")) return null;
        String d = s.substring(5).trim();
        return d.isEmpty() ? null : d;
    }

    /** One POST, with the key in the header and nothing else about the owner in it. */
    public static Result ask(String key, String question, String history, String today) {
        return ask(key, question, history, today, 20000, null);
    }

    /** The same, with the time this call may take and a way to stop it. */
    public static Result ask(String key, String question, String history, String today, int timeoutMs, Stop stop) {
        return ask(key, model(), question, history, today, timeoutMs, stop);
    }

    /** The same, on a named model, so a refusal on one candidate can be followed by the next. */
    public static Result ask(String key, String forModel, String question, String history, String today,
                             int timeoutMs, Stop stop) {
        Result r = new Result();
        if (key == null || key.trim().isEmpty()) {
            r.why = "no key";
            return r;
        }
        HttpURLConnection conn = null;
        try {
            String url = endpoint() + forModel + ":generateContent";
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            int budget = Math.max(500, timeoutMs);
            conn.setConnectTimeout(Math.min(15000, budget));
            conn.setReadTimeout(budget);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("x-goog-api-key", key.trim());
            byte[] out = body(question, history, today).getBytes("UTF-8");
            conn.setFixedLengthStreamingMode(out.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(out);
            }
            r.status = conn.getResponseCode();
            InputStream in = r.status >= 200 && r.status < 300 ? conn.getInputStream() : conn.getErrorStream();
            if (in != null) r.body = read(in);
            if (r.status == 429) r.why = "the live search allowance is spent for now";
            else if (r.status >= 400) r.why = "the search call was refused (" + r.status + ")";
            if (r.status != 200) note("grounded: " + forModel + " answered HTTP " + r.status);
        } catch (Throwable t) {
            r.status = 0;
            r.why = t.getClass().getSimpleName();
        } finally {
            if (conn != null) conn.disconnect();
        }
        return r;
    }

    private static String read(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return new String(bos.toByteArray(), "UTF-8");
    }
}
