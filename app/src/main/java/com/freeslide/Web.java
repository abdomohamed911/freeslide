package com.freeslide;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A plain web search, so a question can be answered with a source. No key, no phone involved.
 * Two news and web feeds first because they are stable and readable, Wikipedia last.
 */
public final class Web {

    public static final class Hit {
        public String title = "";
        public String url = "";
        public String snippet = "";
    }

    private static final Pattern ITEM = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL);
    private static final Pattern TITLE = Pattern.compile("<title>(.*?)</title>", Pattern.DOTALL);
    private static final Pattern LINK = Pattern.compile("<link>(.*?)</link>", Pattern.DOTALL);
    private static final Pattern DESC = Pattern.compile("<description>(.*?)</description>", Pattern.DOTALL);
    private static final Pattern WIKI = Pattern.compile("\"title\":\"([^\"]+)\".*?\"snippet\":\"(.*?)\"", Pattern.DOTALL);

    public static List<Hit> search(String query) {
        if (query == null || query.trim().isEmpty()) return new ArrayList<>();
        String q = query.trim();
        List<Hit> hits = feed("https://news.google.com/rss/search?hl=en-US&gl=US&ceid=US:en&q=" + enc(q));
        if (hits.isEmpty()) hits = feed("https://www.bing.com/search?format=rss&q=" + enc(q));
        if (hits.isEmpty()) hits = wikipedia(q);
        return hits;
    }

    private static List<Hit> feed(String url) {
        List<Hit> out = new ArrayList<>();
        try {
            String body = get(url);
            Matcher m = ITEM.matcher(body);
            while (m.find() && out.size() < 5) {
                String item = m.group(1);
                Hit h = new Hit();
                h.title = text(first(TITLE, item));
                h.url = text(first(LINK, item));
                h.snippet = text(first(DESC, item));
                if (h.snippet.startsWith(h.title)) h.snippet = h.snippet.substring(h.title.length()).trim();
                if (!h.title.isEmpty() && h.url.startsWith("http")) out.add(h);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static List<Hit> wikipedia(String query) {
        List<Hit> out = new ArrayList<>();
        try {
            String body = get("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=3&srsearch="
                    + enc(query));
            Matcher m = WIKI.matcher(body);
            while (m.find() && out.size() < 3) {
                Hit h = new Hit();
                h.title = m.group(1);
                h.snippet = text(m.group(2));
                h.url = "https://en.wikipedia.org/wiki/" + enc(m.group(1).replace(' ', '_'));
                out.add(h);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String first(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1) : "";
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Throwable t) {
            return s;
        }
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Freeslide/1.19");
        c.setRequestProperty("Accept-Language", "en,ar;q=0.8");
        try {
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < 900000) out.write(buf, 0, n);
            in.close();
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            c.disconnect();
        }
    }

    static String text(String raw) {
        if (raw == null) return "";
        String t = raw.replace("<![CDATA[", "").replace("]]>", "");
        t = t.replaceAll("<[^>]+>", " ");
        t = t.replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&#39;", "'");
        t = t.replaceAll("\\s+", " ").trim();
        return t.length() > 320 ? t.substring(0, 320) : t;
    }
}
