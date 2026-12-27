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
import java.util.List;

/**
 * Tavily search, when the owner has saved a key for it. One call, real article addresses and a
 * readable snippet per result, which is what a question needs to be answered with a source.
 *
 * Nothing here is required: without a key, or when the call fails, the app falls back to its own
 * search and the answer still carries a source.
 */
public final class Tavily {

    private static final String URL = "https://api.tavily.com/search";

    public static final class Answer {
        public List<Web.Hit> hits = new ArrayList<>();
        public String error = "";
    }

    public static List<Web.Hit> search(String query, String key) {
        return searchFor(query, key).hits;
    }

    /** The results, and why there were none, so the log can say which it was. */
    public static Answer searchFor(String query, String key) {
        Answer out = new Answer();
        if (query == null || query.trim().isEmpty()) {
            out.error = "no query";
            return out;
        }
        if (key == null || key.trim().isEmpty()) {
            out.error = "no key";
            return out;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("query", query.trim());
            body.put("search_depth", "basic");
            body.put("topic", "general");
            body.put("max_results", 5);
            body.put("include_answer", false);
            body.put("include_raw_content", false);
            body.put("include_images", false);

            String raw = post(URL, body.toString(), key);
            JSONObject o = new JSONObject(raw);
            if (o.has("error")) {
                out.error = o.optString("error", "search failed");
                return out;
            }
            JSONArray results = o.optJSONArray("results");
            if (results != null) {
                for (int i = 0; i < results.length() && out.hits.size() < 6; i++) {
                    JSONObject r = results.optJSONObject(i);
                    if (r == null) continue;
                    Web.Hit h = new Web.Hit();
                    h.title = r.optString("title", "").trim();
                    h.url = r.optString("url", "").trim();
                    h.publisher = Web.host(h.url);
                    h.snippet = r.optString("content", "").trim();
                    if (h.snippet.length() > 300) h.snippet = h.snippet.substring(0, 300).trim();
                    if (!h.title.isEmpty() && h.url.startsWith("http")) out.hits.add(h);
                }
            }
            if (out.hits.isEmpty()) out.error = "the search came back empty";
        } catch (Throwable t) {
            out.error = t.getClass().getSimpleName();
        }
        return out;
    }

    private static String post(String url, String body, String key) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(10000);
        c.setReadTimeout(25000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Authorization", "Bearer " + key.trim());
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        if (in != null) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && buf.size() < 600000) buf.write(b, 0, n);
            in.close();
        }
        String text = new String(buf.toByteArray(), StandardCharsets.UTF_8);
        c.disconnect();
        if (code >= 400 && (text == null || text.isEmpty())) throw new IllegalStateException("HTTP " + code);
        return text;
    }
}
