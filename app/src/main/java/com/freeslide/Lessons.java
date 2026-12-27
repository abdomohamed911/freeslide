package com.freeslide;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What worked, kept on the phone. A lesson is one short line tied to a kind of task, written only
 * from the owner's own corrections and from a run that was checked on screen. Never a password,
 * never a code, never something read off a screen.
 */
public final class Lessons {

    public static final class Lesson {
        public String id = "";
        public String task = "";
        public String text = "";
        public long at = 0;
        public int uses = 0;
    }

    private static final List<Lesson> ALL = new ArrayList<>();
    private static File file;
    private static Context app;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "the", "and", "for", "with", "that", "this", "from", "into", "then", "than", "you", "your",
            "على", "في", "من", "الى", "إلى", "عن", "مع", "هو", "هي", "ثم", "او", "أو", "ان", "أن", "اللي"));

    public static synchronized void init(Context c) {
        if (c == null) return;
        app = c.getApplicationContext();
        if (file == null) file = new File(app.getFilesDir(), "lessons.json");
        if (ALL.isEmpty()) load();
    }

    public static synchronized List<Lesson> all() {
        List<Lesson> out = new ArrayList<>(ALL);
        Collections.sort(out, new Comparator<Lesson>() {
            public int compare(Lesson a, Lesson b) {
                return Long.compare(b.at, a.at);
            }
        });
        return out;
    }

    public static synchronized void remove(String id) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).id.equals(id)) {
                ALL.remove(i);
                save();
                return;
            }
        }
    }

    public static synchronized void update(String id, String text) {
        for (Lesson l : ALL) {
            if (l.id.equals(id)) {
                l.text = clip(text);
                save();
                return;
            }
        }
    }

    /** Adds one lesson. Refused when it looks like a secret or a code. */
    public static synchronized boolean add(String task, String text) {
        if (!safe(task) || !safe(text)) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        Lesson l = new Lesson();
        l.id = UUID.randomUUID().toString();
        l.task = clip(task);
        l.text = clip(t);
        l.at = System.currentTimeMillis();
        ALL.add(l);
        while (ALL.size() > 200) ALL.remove(0);
        save();
        return true;
    }

    /** The lessons that share words with this task, best first. */
    public static synchronized List<Lesson> relevant(String goal, int max) {
        List<Lesson> out = new ArrayList<>();
        if (goal == null || goal.trim().isEmpty()) return out;
        Set<String> want = words(goal);
        final Map<String, Integer> score = new HashMap<>();
        for (Lesson l : ALL) {
            int s = 0;
            for (String w : words(l.task)) if (want.contains(w)) s++;
            if (s > 0) {
                score.put(l.id, s);
                out.add(l);
            }
        }
        Collections.sort(out, new Comparator<Lesson>() {
            public int compare(Lesson a, Lesson b) {
                int sa = score.containsKey(a.id) ? score.get(a.id) : 0;
                int sb = score.containsKey(b.id) ? score.get(b.id) : 0;
                if (sa != sb) return sb - sa;
                return Long.compare(b.at, a.at);
            }
        });
        List<Lesson> top = new ArrayList<>();
        for (int i = 0; i < out.size() && i < max; i++) top.add(out.get(i));
        return top;
    }

    public static synchronized void used(String id) {
        for (Lesson l : ALL) {
            if (l.id.equals(id)) {
                l.uses++;
                save();
                return;
            }
        }
    }

    private static Set<String> words(String s) {
        Set<String> out = new HashSet<>();
        if (s == null) return out;
        for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (w.length() < 3) continue;
            if (STOP.contains(w)) continue;
            out.add(w);
        }
        return out;
    }

    /** Nothing that looks like a password, a key or a one time code is ever written down. */
    static boolean safe(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty()) return false;
        String low = t.toLowerCase(Locale.ROOT);
        if (low.matches("(?s).*(sk-|aiza|ghp_|xoxb-|bearer )[a-z0-9_\\-]{8,}.*")) return false;
        if (low.matches("(?s).*(password|passcode|\\bpin\\b|\\botp\\b|رمز|كلمة السر).*")) return false;
        return true;
    }

    private static String clip(String s) {
        String t = s == null ? "" : s.replace('\n', ' ').trim();
        return t.length() > 240 ? t.substring(0, 240) : t;
    }

    private static synchronized void save() {
        final Context c = app;
        if (c == null) return;
        final String body = toJson();
        IO.execute(() -> {
            try {
                File f = new File(c.getFilesDir(), "lessons.json");
                File tmp = new File(c.getFilesDir(), "lessons.json.tmp");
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
            JSONArray arr = new JSONArray();
            for (Lesson l : ALL) {
                JSONObject o = new JSONObject();
                o.put("id", l.id);
                o.put("task", l.task);
                o.put("text", l.text);
                o.put("at", l.at);
                o.put("uses", l.uses);
                arr.put(o);
            }
            return new JSONObject().put("lessons", arr).toString();
        } catch (Throwable t) {
            return "{\"lessons\":[]}";
        }
    }

    private static void load() {
        try {
            if (file == null || !file.exists()) return;
            String body = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            JSONArray arr = new JSONObject(body).optJSONArray("lessons");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Lesson l = new Lesson();
                l.id = o.optString("id", UUID.randomUUID().toString());
                l.task = o.optString("task", "");
                l.text = o.optString("text", "");
                l.at = o.optLong("at", 0);
                l.uses = o.optInt("uses", 0);
                if (!l.text.isEmpty()) ALL.add(l);
            }
        } catch (Throwable ignored) {
        }
    }
}
