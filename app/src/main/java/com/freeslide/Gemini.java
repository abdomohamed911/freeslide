package com.freeslide;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Google Search grounding, on the model Google gives it to for free: gemini-2.5-flash-lite,
 * 500 grounded prompts a day on the free tier, shared with 2.5 Flash. Sources come back in the
 * grounding metadata, not from the model's prose.
 */
public final class Gemini {

    public static final String SEARCH_MODEL = "gemini-2.5-flash-lite";
    private static final String HOST = "https://generativelanguage.googleapis.com";

    public static final class Answer {
        public String text = "";
        public List<String> sources = new ArrayList<>();
        public String error = "";
    }

    /** One grounded question. No phone, no screen, no key beyond the one already saved. */
    public static Answer grounded(String question, String key) {
        Answer a = new Answer();
        if (key == null || key.trim().isEmpty()) {
            a.error = "no key";
            return a;
        }
        try {
            JSONObject body = new JSONObject();
            JSONArray contents = new JSONArray();
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text",
                    "Answer the owner's question in the language he wrote it in. Use the web search. Two to four short "
                            + "sentences, plain words, no markdown, no link list: the sources are shown separately. If the "
                            + "search does not answer it, say so plainly instead of guessing.\n\nQUESTION: " + question));
            contents.put(new JSONObject().put("role", "user").put("parts", parts));
            body.put("contents", contents);
            JSONArray tools = new JSONArray();
            tools.put(new JSONObject().put("google_search", new JSONObject()));
            body.put("tools", tools);

            String raw = post(HOST + "/v1beta/models/" + SEARCH_MODEL + ":generateContent", body.toString(), key);
            JSONObject o = new JSONObject(raw);
            if (o.has("error")) {
                JSONObject e = o.optJSONObject("error");
                a.error = e == null ? "search failed" : e.optString("message", "search failed");
                return a;
            }
            // Text: the generateContent shape first, then the newer steps shape.
            StringBuilder text = new StringBuilder();
            JSONArray cands = o.optJSONArray("candidates");
            if (cands != null && cands.length() > 0) {
                JSONObject cand = cands.optJSONObject(0);
                JSONObject content = cand == null ? null : cand.optJSONObject("content");
                JSONArray cparts = content == null ? null : content.optJSONArray("parts");
                if (cparts != null) {
                    for (int k = 0; k < cparts.length(); k++) {
                        JSONObject p = cparts.optJSONObject(k);
                        if (p == null) continue;
                        String t = p.optString("text", "");
                        if (!t.isEmpty()) {
                            if (text.length() > 0) text.append('\n');
                            text.append(t);
                        }
                    }
                }
            }
            if (text.length() == 0) {
                JSONArray steps = o.optJSONArray("steps");
                if (steps != null) {
                    for (int k = 0; k < steps.length(); k++) {
                        JSONObject st = steps.optJSONObject(k);
                        if (st == null || !"model_output".equals(st.optString("type"))) continue;
                        JSONArray content = st.optJSONArray("content");
                        if (content == null) continue;
                        for (int m = 0; m < content.length(); m++) {
                            JSONObject part = content.optJSONObject(m);
                            String t = part == null ? "" : part.optString("text", "");
                            if (!t.isEmpty()) {
                                if (text.length() > 0) text.append('\n');
                                text.append(t);
                            }
                        }
                    }
                }
            }
            a.text = text.toString().trim();

            // Sources: whatever the response calls a citation, in either shape.
            Set<String> src = new LinkedHashSet<>();
            java.util.regex.Matcher m1 = java.util.regex.Pattern
                    .compile("\"web\"\\s*:\\s*\\{[^}]*\"uri\"\\s*:\\s*\"(https?://[^\"]+)\"")
                    .matcher(raw);
            while (m1.find()) src.add(m1.group(1));
            java.util.regex.Matcher m3 = java.util.regex.Pattern
                    .compile("\"type\"\\s*:\\s*\"url_citation\"\\s*,\\s*\"url\"\\s*:\\s*\"(https?://[^\"]+)\"")
                    .matcher(raw);
            while (m3.find()) src.add(m3.group(1));
            java.util.regex.Matcher m2 = java.util.regex.Pattern
                    .compile("\"url_citation\"[^}]*?\"url\"\\s*:\\s*\"(https?://[^\"]+)\"")
                    .matcher(raw);
            while (m2.find()) src.add(m2.group(1));
            a.sources = new ArrayList<>(src);
            if (a.text.isEmpty()) a.error = "the search came back empty";
        } catch (Throwable t) {
            a.error = t.getClass().getSimpleName();
        }
        return a;
    }

    private static String post(String url, String body, String key) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(10000);
        c.setReadTimeout(40000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("x-goog-api-key", key.trim());
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        if (in != null) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && buf.size() < 800000) buf.write(b, 0, n);
            in.close();
        }
        String text = new String(buf.toByteArray(), StandardCharsets.UTF_8);
        c.disconnect();
        if (code >= 400 && (text == null || text.isEmpty())) {
            throw new IllegalStateException("HTTP " + code);
        }
        return text;
    }

    /** One plain sentence for the chat when the grounded call does not work. */
    public static String explain(String error) {
        if (error == null || error.isEmpty()) return "the search did not answer";
        String e = error.toLowerCase(java.util.Locale.US);
        if (e.contains("quota") || e.contains("429") || e.contains("resource_exhausted"))
            return "the free search allowance is used up for today";
        if (e.contains("api key") || e.contains("permission") || e.contains("401") || e.contains("403"))
            return "the key was refused";
        return error.length() > 120 ? error.substring(0, 120) : error;
    }
}
