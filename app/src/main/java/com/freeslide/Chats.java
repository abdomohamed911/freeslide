package com.freeslide;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Every conversation, on the phone. One file, no keys, no network. A chat keeps its own messages so a
 * task that runs in one chat never writes into another.
 */
public final class Chats {

    public static final class Msg {
        public final String who;   // you, agent, step
        public final String text;
        public final long at;
        Msg(String who, String text, long at) {
            this.who = who;
            this.text = text;
            this.at = at;
        }
    }

    public static final class Chat {
        public String id = "";
        public String title = "";
        public long created = 0;
        public long updated = 0;
        public final List<Msg> msgs = new ArrayList<>();

        public String shownTitle() {
            if (title != null && !title.trim().isEmpty()) return title.trim();
            for (Msg m : msgs) {
                if ("you".equals(m.who) && m.text != null && !m.text.trim().isEmpty()) {
                    String t = m.text.trim().replace('\n', ' ');
                    return t.length() > 40 ? t.substring(0, 40) + "…" : t;
                }
            }
            return "New chat";
        }
    }

    private static final List<Chat> ALL = new ArrayList<>();
    private static volatile String openId = "";
    private static File file;
    private static Context app;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    public static synchronized void init(Context c) {
        if (c == null) return;
        app = c.getApplicationContext();
        if (file == null) file = new File(app.getFilesDir(), "chats.json");
        if (ALL.isEmpty()) load();
        if (ALL.isEmpty()) {
            Chat c1 = new Chat();
            c1.id = UUID.randomUUID().toString();
            c1.created = c1.updated = System.currentTimeMillis();
            ALL.add(c1);
        }
        if (openId.isEmpty() || find(openId) == null) openId = ALL.get(0).id;
    }

    private static Chat find(String id) {
        if (id == null) return null;
        for (Chat c : ALL) if (c.id.equals(id)) return c;
        return null;
    }

    public static synchronized String openId() {
        return openId;
    }

    public static synchronized Chat open() {
        Chat c = find(openId);
        return c == null ? (ALL.isEmpty() ? null : ALL.get(0)) : c;
    }

    public static synchronized void open(String id) {
        if (find(id) != null) openId = id;
    }

    /** Newest first. */
    public static synchronized List<Chat> all() {
        List<Chat> out = new ArrayList<>(ALL);
        Collections.sort(out, new Comparator<Chat>() {
            public int compare(Chat a, Chat b) {
                return Long.compare(b.updated, a.updated);
            }
        });
        return out;
    }

    public static synchronized Chat newChat() {
        Chat c = new Chat();
        c.id = UUID.randomUUID().toString();
        c.created = c.updated = System.currentTimeMillis();
        ALL.add(c);
        openId = c.id;
        save();
        return c;
    }

    public static synchronized void remove(String id) {
        Chat c = find(id);
        if (c == null) return;
        ALL.remove(c);
        if (ALL.isEmpty()) newChat();
        if (openId.equals(id)) openId = ALL.get(0).id;
        save();
    }

    public static synchronized void rename(String id, String title) {
        Chat c = find(id);
        if (c == null) return;
        c.title = title == null ? "" : title.trim();
        save();
    }

    public static synchronized void add(String chatId, String who, String text) {
        if (text == null) return;
        // Only text is ever written: Google's suggestions and its links are drawn live and not stored.
        text = Stored.onlyText(text);
        if (text.isEmpty()) return;
        Chat c = find(chatId);
        if (c == null) c = open();
        if (c == null) {
            c = new Chat();
            c.id = UUID.randomUUID().toString();
            c.created = c.updated = System.currentTimeMillis();
            ALL.add(c);
            openId = c.id;
        }
        c.msgs.add(new Msg(who, text, System.currentTimeMillis()));
        c.updated = System.currentTimeMillis();
        while (c.msgs.size() > 400) c.msgs.remove(0);
        save();
    }

    public static synchronized List<Msg> last(String chatId, int n) {
        Chat c = find(chatId);
        ArrayList<Msg> out = new ArrayList<>();
        if (c == null) return out;
        int from = Math.max(0, c.msgs.size() - n);
        for (int i = from; i < c.msgs.size(); i++) out.add(c.msgs.get(i));
        return out;
    }

    /** The conversation so far, as the model needs it: what he asked and what was said back. */
    public static synchronized List<String[]> history(String chatId, int n) {
        List<String[]> out = new ArrayList<>();
        Chat c = find(chatId);
        if (c == null) return out;
        int from = Math.max(0, c.msgs.size() - n);
        for (int i = from; i < c.msgs.size(); i++) {
            Msg m = c.msgs.get(i);
            if ("step".equals(m.who)) continue;
            out.add(new String[]{m.who, m.text});
        }
        return out;
    }

    private static synchronized void save() {
        final Context c = app;
        if (c == null) return;
        final String body = toJson();
        IO.execute(() -> {
            try {
                File f = new File(c.getFilesDir(), "chats.json");
                File tmp = new File(c.getFilesDir(), "chats.json.tmp");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
                if (!tmp.renameTo(f)) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                    //noinspection ResultOfMethodCallIgnored
                    tmp.renameTo(f);
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private static String toJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("open", openId);
            JSONArray arr = new JSONArray();
            for (Chat c : ALL) {
                JSONObject o = new JSONObject();
                o.put("id", c.id);
                o.put("title", c.title);
                o.put("created", c.created);
                o.put("updated", c.updated);
                JSONArray ms = new JSONArray();
                for (Msg m : c.msgs) {
                    JSONObject mo = new JSONObject();
                    mo.put("who", m.who);
                    mo.put("text", m.text);
                    mo.put("at", m.at);
                    ms.put(mo);
                }
                o.put("msgs", ms);
                arr.put(o);
            }
            root.put("chats", arr);
            return root.toString();
        } catch (Throwable t) {
            return "{\"chats\":[]}";
        }
    }

    private static void load() {
        try {
            File f = file;
            if (f == null || !f.exists()) return;
            String body = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            // A build before this one stored Google's suggestion blocks with the message. They are not
            // text, so the file is rewritten once without them: a migration, not only a change of habit.
            boolean hadSuggestions = body.contains("\"search\"") || body.contains("<div");
            long now = System.currentTimeMillis();
            JSONObject root = new JSONObject(body);
            JSONArray arr = root.optJSONArray("chats");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Chat c = new Chat();
                c.id = o.optString("id", UUID.randomUUID().toString());
                c.title = o.optString("title", "");
                c.created = o.optLong("created", System.currentTimeMillis());
                c.updated = o.optLong("updated", c.created);
                JSONArray ms = o.optJSONArray("msgs");
                if (ms != null) {
                    for (int j = 0; j < ms.length(); j++) {
                        JSONObject mo = ms.optJSONObject(j);
                        if (mo == null) continue;
                        long at = mo.optLong("at", c.created);
                        // The terms give two years for grounded text kept as chat history, so an older
                        // message is dropped on read rather than kept for ever.
                        if (Stored.expired(at, now)) continue;
                        c.msgs.add(new Msg(mo.optString("who", "agent"), Stored.onlyText(mo.optString("text", "")), at));
                    }
                }
                ALL.add(c);
            }
            openId = root.optString("open", "");
            if (hadSuggestions) {
                save();
                Journal.line("chats: dropped stored search suggestions, which are never written");
            }
        } catch (Throwable ignored) {
        }
    }
}
