package com.freeslide;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A plain web search, so a question can be answered with a source. No key, no phone involved.
 * Google News first because it is the only free feed that finds a current article reliably, then
 * Bing, then Wikipedia.
 *
 * Google News hands back a wrapped link that only its own page can unwrap, so its results keep the
 * headline and the publisher's address and lose the wrapper. A result is shown as one readable
 * line, never as a 300 character redirect.
 */
public final class Web {

    public static final class Hit {
        public String title = "";
        /** A real article address, empty when the feed only gives a wrapper. */
        public String url = "";
        /** The publisher, like sport.es, empty when unknown. */
        public String publisher = "";
        /** When the feed says it was published, in milliseconds; 0 when it does not say. */
        public long published;
        public String snippet = "";
        /** The readable text of the page itself, when the app could fetch it. */
        public String body = "";

        /** One readable line for the chat: the headline, then the address or the publisher. */
        public String line() {
            if (!url.isEmpty()) return title + " - " + url;
            if (!publisher.isEmpty()) return title + " - " + publisher;
            return title;
        }
    }

    /** The end of the whole search, in milliseconds, or 0 when no deadline was set. */
    private static volatile long deadline = 0;

    private static final Pattern ITEM = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL);
    private static final Pattern TITLE = Pattern.compile("<title>(.*?)</title>", Pattern.DOTALL);
    private static final Pattern LINK = Pattern.compile("<link>(.*?)</link>", Pattern.DOTALL);
    private static final Pattern DESC = Pattern.compile("<description>(.*?)</description>", Pattern.DOTALL);
    private static final Pattern PUBDATE = Pattern.compile("<pubDate>(.*?)</pubDate>", Pattern.DOTALL);
    private static final Pattern SOURCE = Pattern.compile("<source\\s+url=\"([^\"]*)\"[^>]*>(.*?)</source>", Pattern.DOTALL);
    private static final Pattern WIKI = Pattern.compile("\"title\":\"([^\"]+)\".*?\"snippet\":\"(.*?)\"", Pattern.DOTALL);
    private static final String NEWS_WRAPPER = "news.google.com/rss/articles/";

    /** The search as a whole, with a deadline: when the time is up, the fetch stops instead of waiting. */
    public static List<Hit> search(String query, long endMs) {
        deadline = endMs;
        try {
            return search(query);
        } finally {
            deadline = 0;
        }
    }

    public static List<Hit> search(String query) {
        if (query == null || query.trim().isEmpty()) return new ArrayList<>();
        String q = query.trim();
        List<Hit> hits = keepRelevant(q, news(q));
        if (hits.size() < 3) addNew(hits, keepRelevant(q, bing(q)));
        if (hits.isEmpty()) {
            // Nothing at all: try the question with its filler words taken out before giving up.
            String wide = widen(q);
            if (!wide.equalsIgnoreCase(q)) {
                hits = keepRelevant(wide, news(wide));
                if (hits.size() < 3) addNew(hits, keepRelevant(wide, bing(wide)));
            }
        }
        if (hits.isEmpty()) hits = keepRelevant(q, wikipedia(q));
        // Newest first, undated last: a feed hands back whatever it likes, and a two-year-old headline
        // with no date reads exactly like today's.
        NewsDate.sortNewestFirst(hits, h -> h.published);
        fillBodies(hits, q);
        return hits;
    }

    /** The readable text of a page, so a question a headline cannot answer gets the article itself. */
    static String pageText(String url, int max) {
        return pageText(url, max, 8000, 12000);
    }

    /** The same, inside a time budget: a page that cannot answer within it is skipped. */
    static String pageText(String url, int max, int connectMs, int readMs) {
        try {
            String html = get(url, connectMs, readMs);
            if (html == null || html.isEmpty()) return "";
            String t = html.replaceAll("(?is)<script.*?</script>", " ")
                    .replaceAll("(?is)<style.*?</style>", " ")
                    .replaceAll("(?s)<[^>]+>", " ")
                    .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
                    .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
                    .replaceAll("\\s+", " ").trim();
            return t.length() > max ? t.substring(0, max) : t;
        } catch (Throwable t) {
            return "";
        }
    }

    /** How long one page gets before it is dropped. */
    static final int PAGE_BUDGET_MS = 4000;
    /** How many pages are read at once. */
    static final int PAGES = 5;

    /**
     * Fills in the page text for up to five results, all at the same time, each with four seconds.
     *
     * They used to be read one after another, so five slow pages cost the answer a minute before the
     * model had even been called. A page slower than the budget is skipped and its headline stands
     * alone, and only the parts that mention something the query asked about are kept.
     */
    static void fillBodies(List<Hit> hits, String query) {
        if (hits == null || hits.isEmpty()) return;
        List<Hit> todo = new ArrayList<>();
        for (Hit h : hits) {
            if (todo.size() >= PAGES) break;
            if (h == null || h.url == null || h.url.isEmpty()) continue;
            todo.add(h);
        }
        List<Thread> threads = new ArrayList<>();
        for (Hit h : todo) {
            Thread t = new Thread(() -> {
                String text = pageText(h.url, 1600, PAGE_BUDGET_MS, PAGE_BUDGET_MS);
                if (text.length() > 120) h.body = keepRelevantPart(text, query);
            }, "page");
            t.setDaemon(true);
            threads.add(t);
            t.start();
        }
        long until = System.currentTimeMillis() + PAGE_BUDGET_MS + 800L;
        for (Thread t : threads) {
            long left = until - System.currentTimeMillis();
            if (left <= 0) break;
            try {
                t.join(left);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    /** The sentences of a page that mention something the query asked about, or the opening of it. */
    static String keepRelevantPart(String text, String query) {
        if (text == null || text.isEmpty()) return "";
        List<String> words = new ArrayList<>();
        if (query != null) {
            for (String w : query.toLowerCase(java.util.Locale.US).split("[^\\p{L}\\p{N}]+")) {
                if (w.length() >= 3) words.add(w);
            }
        }
        if (words.isEmpty()) return text;
        StringBuilder sb = new StringBuilder();
        for (String sentence : text.split("(?<=[.!?])\\s+")) {
            String low = sentence.toLowerCase(java.util.Locale.US);
            for (String w : words) {
                if (low.contains(w)) {
                    sb.append(sentence.trim()).append(' ');
                    break;
                }
            }
            if (sb.length() > 1200) break;
        }
        return sb.length() >= 40 ? sb.toString().trim() : text.substring(0, Math.min(400, text.length()));
    }

    /**
     * A feed answers a query it does not understand with whatever is popular, so a result has to
     * mention something the question asked about. A year in the question has to be in the result.
     */
    static List<Hit> keepRelevant(String query, List<Hit> hits) {
        List<Hit> out = new ArrayList<>();
        if (hits == null) return out;
        List<String> words = new ArrayList<>();
        List<String> years = new ArrayList<>();
        for (String w : query.toLowerCase(java.util.Locale.US).split("[^\\p{L}\\p{N}]+")) {
            if (w.isEmpty()) continue;
            if (w.matches("\\d{4}")) years.add(w);
            else if (w.length() >= 3) words.add(w);
        }
        for (Hit h : hits) {
            String hay = (h.title + " " + h.snippet).toLowerCase(java.util.Locale.US);
            boolean yearOk = years.isEmpty();
            for (String y : years) {
                if (hay.contains(y)) {
                    yearOk = true;
                    break;
                }
            }
            if (!yearOk) continue;
            boolean wordOk = words.isEmpty();
            for (String w : words) {
                if (hay.contains(w)) {
                    wordOk = true;
                    break;
                }
            }
            if (wordOk) out.add(h);
        }
        return out;
    }

    /** The line the chat shows under an answer, from the number the model picked. */
    public static String sourceLine(List<Hit> hits, String spec) {
        if (spec == null) return "";
        String s = spec.trim();
        if (s.isEmpty() || s.toLowerCase(java.util.Locale.US).startsWith("none")) return "";
        Matcher m = Pattern.compile("^#?(\\d{1,2})\\b").matcher(s);
        if (m.find()) {
            try {
                int n = Integer.parseInt(m.group(1));
                if (n >= 1 && n <= hits.size()) return hits.get(n - 1).line();
            } catch (Throwable ignored) {
            }
        }
        // Anything else the model wrote is only kept when it is short and has no wrapper in it.
        if (s.length() <= 120 && !s.contains(NEWS_WRAPPER) && !s.startsWith("http")) return s;
        return hits.isEmpty() ? "" : hits.get(0).line();
    }

    private static void addNew(List<Hit> into, List<Hit> more) {
        Set<String> seen = new LinkedHashSet<>();
        for (Hit h : into) seen.add(key(h));
        for (Hit h : more) {
            if (into.size() >= 8) return;
            if (seen.add(key(h))) into.add(h);
        }
    }

    private static String key(Hit h) {
        String t = h.title.toLowerCase(java.util.Locale.US).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        return t.length() > 48 ? t.substring(0, 48) : t;
    }

    private static List<Hit> news(String query) {
        List<Hit> out = new ArrayList<>();
        try {
            // An Arabic question gets the Arabic feed, otherwise the feed answers in English and the
            // results have nothing to do with what was asked.
            String loc = hasArabic(query) ? "hl=ar&gl=EG&ceid=EG:ar" : "hl=en-US&gl=US&ceid=US:en";
            String body = get("https://news.google.com/rss/search?" + loc + "&q=" + enc(query));
            Matcher m = ITEM.matcher(body);
            while (m.find() && out.size() < 6) {
                String item = m.group(1);
                Hit h = new Hit();
                h.title = text(first(TITLE, item));
                // The description of a Google News item is only the wrapped link again, so it is dropped:
                // a snippet the model can read is worth more than one it can only copy a wrapper out of.
                h.snippet = "";
                Matcher sm = SOURCE.matcher(item);
                if (sm.find()) {
                    h.publisher = host(sm.group(1));
                    String who = text(sm.group(2));
                    // The headline ends with " - Publisher"; the publisher has its own field.
                    if (!who.isEmpty() && h.title.endsWith(" - " + who)) {
                        h.title = h.title.substring(0, h.title.length() - who.length() - 3).trim();
                    }
                }
                h.published = NewsDate.parse(text(first(PUBDATE, item)));
                String link = text(first(LINK, item));
                // A wrapper is not an address: keep it out of the chat entirely.
                if (link.startsWith("http") && !link.contains(NEWS_WRAPPER)) h.url = link;
                if (h.snippet.startsWith(h.title)) h.snippet = h.snippet.substring(h.title.length()).trim();
                if (!h.title.isEmpty() && (!h.url.isEmpty() || !h.publisher.isEmpty())) out.add(h);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static List<Hit> bing(String query) {
        List<Hit> out = new ArrayList<>();
        try {
            String body = get("https://www.bing.com/search?format=rss&q=" + enc(query));
            Matcher m = ITEM.matcher(body);
            while (m.find() && out.size() < 5) {
                String item = m.group(1);
                Hit h = new Hit();
                h.title = text(first(TITLE, item));
                h.url = text(first(LINK, item));
                h.snippet = text(first(DESC, item));
                h.published = NewsDate.parse(text(first(PUBDATE, item)));
                if (h.snippet.startsWith(h.title)) h.snippet = h.snippet.substring(h.title.length()).trim();
                if (!h.title.isEmpty() && h.url.startsWith("http")) {
                    h.publisher = host(h.url);
                    out.add(h);
                }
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
                h.publisher = "en.wikipedia.org";
                out.add(h);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    static boolean hasArabic(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) return true;
        }
        return false;
    }

    /** The same question with the filler words taken out, for a feed that answered nothing. */
    static String widen(String query) {
        String[] words = query.replaceAll("[?؟!.,،]", " ").trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        int kept = 0;
        for (String w : words) {
            if (w.length() < 3) continue;
            String low = w.toLowerCase(java.util.Locale.US);
            if (low.equals("the") || low.equals("and") || low.equals("for") || low.equals("with")
                    || low.equals("what") || low.equals("who") || low.equals("which") || low.equals("today")
                    || low.equals("now") || low.equals("current") || low.equals("latest") || low.equals("give")
                    || low.equals("tell") || low.equals("about") || low.equals("from")) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
            if (++kept >= 6) break;
        }
        return sb.length() == 0 ? query.trim() : sb.toString();
    }

    static String host(String url) {
        if (url == null) return "";
        String u = url.trim();
        int i = u.indexOf("://");
        if (i >= 0) u = u.substring(i + 3);
        int slash = u.indexOf('/');
        if (slash >= 0) u = u.substring(0, slash);
        if (u.startsWith("www.")) u = u.substring(4);
        return u;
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
        return get(url, 8000, 12000);
    }

    /** The same, with the time each hop may take: a page slower than the budget is not worth waiting for. */
    private static String get(String url, int connectMs, int readMs) throws Exception {
        String current = url;
        // The deadline the whole search was given. With less than half a second left there is no point
        // starting a fetch, so it throws instead; otherwise the two timeouts are clamped to what is left.
        long left = deadline - System.currentTimeMillis();
        if (deadline > 0 && left < 500L) {
            throw new java.net.SocketTimeoutException("search time is up");
        }
        if (deadline > 0) {
            connectMs = (int) Math.max(200L, Math.min(connectMs, left));
            readMs = (int) Math.max(200L, Math.min(readMs, left));
        }
        // Five hops is enough for the redirects real pages use, and a loop that never ends is not.
        for (int hop = 0; hop < 5; hop++) {
            // HTTPS only, and every hop checked: a redirect that drops to http is refused rather than
            // followed. The app's network settings say cleartext is not allowed; this is that rule
            // where the addresses actually are.
            String why = Urls.refuse(current);
            if (why != null) {
                Journal.line("web: not fetched, " + why);
                throw new IllegalArgumentException(why);
            }
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(connectMs);
            c.setReadTimeout(readMs);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Freeslide/1.24");
            c.setRequestProperty("Accept-Language", "en,ar;q=0.8");
            try {
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String next = Urls.redirect(c.getHeaderField("Location"), current);
                    if (next == null) {
                        Journal.line("web: a redirect from " + hostOf(current) + " was not followed");
                        return "";
                    }
                    current = next;
                    continue;
                }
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
        Journal.line("web: too many redirects, gave up");
        return "";
    }

    private static String hostOf(String url) {
        try {
            String u = url == null ? "" : url;
            int i = u.indexOf("://");
            if (i < 0) return "";
            int start = i + 3;
            int end = start;
            while (end < u.length() && u.charAt(end) != '/' && u.charAt(end) != '?') end++;
            return u.substring(start, end);
        } catch (Throwable t) {
            return "";
        }
    }

    static String text(String raw) {
        if (raw == null) return "";
        String t = raw.replace("<![CDATA[", "").replace("]]>", "");
        t = t.replaceAll("<[^>]+>", " ");
        t = t.replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&#39;", "'");
        // Unescaping can turn a feed's own markup back into tags; they are never useful in a snippet.
        t = t.replaceAll("<[^>]+>", " ");
        t = t.replaceAll("\\s+", " ").trim();
        return t.length() > 320 ? t.substring(0, 320) : t;
    }
}
