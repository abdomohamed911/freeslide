package com.freeslide;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A small HTTP server on the phone so another app, or an AI on the other end of a tunnel,
 * can read the screen and act on it. Every call needs the token from the app.
 */
public final class HttpApi {

    /** Wrong tokens in a row, and the time the door opens again. */
    private static int failedAuth = 0;
    private static long lockedUntil = 0;

    private static volatile boolean running = false;
    private static ServerSocket server;

    public static boolean running() {
        return running;
    }

    public static synchronized void start(Context c) {
        if (running) return;
        final Context ctx = c.getApplicationContext();
        running = true;
        Thread t = new Thread(() -> {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                String host = Prefs.apiLan() ? "0.0.0.0" : "127.0.0.1";
                s.bind(new InetSocketAddress(host, Prefs.apiPort()));
                server = s;
                Journal.line("control api listening on " + host + ":" + Prefs.apiPort());
                while (running) {
                    Socket client = s.accept();
                    Thread w = new Thread(() -> handle(ctx, client), "api-call");
                    w.setDaemon(true);
                    w.start();
                }
            } catch (Throwable e) {
                Journal.line("control api stopped: " + e.getClass().getSimpleName());
            } finally {
                running = false;
                try {
                    if (server != null) server.close();
                } catch (Throwable ignored) {
                }
                server = null;
            }
        }, "api");
        t.setDaemon(true);
        t.start();
    }

    public static synchronized void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (Throwable ignored) {
        }
        server = null;
    }

    private static void handle(Context ctx, Socket socket) {
        try {
            socket.setSoTimeout(20000);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            String first = readLine(in);
            if (first == null) {
                socket.close();
                return;
            }
            String[] parts = first.split(" ");
            String method = parts.length > 0 ? parts[0].toUpperCase(Locale.US) : "GET";
            String path = parts.length > 1 ? parts[1] : "/";
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);

            Map<String, String> headers = new HashMap<>();
            String line;
            int guard = 0;
            while ((line = readLine(in)) != null && !line.isEmpty() && guard++ < 120) {
                int c = line.indexOf(':');
                if (c > 0) headers.put(line.substring(0, c).trim().toLowerCase(Locale.US), line.substring(c + 1).trim());
            }
            int len = 0;
            try {
                len = Integer.parseInt(headers.getOrDefault("content-length", "0"));
            } catch (Throwable ignored) {
            }
            String body = "";
            if (len > 0 && len < 262144) {
                byte[] b = new byte[len];
                int read = 0;
                while (read < len) {
                    int n = in.read(b, read, len - read);
                    if (n < 0) break;
                    read += n;
                }
                body = new String(b, 0, read, StandardCharsets.UTF_8);
            }

            String auth = headers.getOrDefault("authorization", "");
            if (System.currentTimeMillis() < lockedUntil) {
                reply(out, 429, "{\"ok\":false,\"error\":\"too many wrong tokens, wait a minute\"}");
                socket.close();
                return;
            }
            if (!Token.same(auth, "Bearer " + Prefs.apiToken())) {
                failedAuth++;
                // A token that is being guessed is not a token that is being used. After a handful of
                // wrong answers the door shuts for a while, so a four-digit guess cannot be walked
                // through in a minute.
                if (failedAuth >= 5) {
                    lockedUntil = System.currentTimeMillis() + 60_000L;
                    Journal.line("local api: too many wrong tokens, closed for a minute");
                    reply(out, 429, "{\"ok\":false,\"error\":\"too many wrong tokens, wait a minute\"}");
                    socket.close();
                    return;
                }
                reply(out, 401, "{\"ok\":false,\"error\":\"send Authorization: Bearer <token>, the token is on the app screen\"}");
                socket.close();
                return;
            }
            reply(out, 200, route(ctx, method, path, body));
            socket.close();
        } catch (Throwable t) {
            try {
                socket.close();
            } catch (Throwable ignored) {
            }
        }
    }

    public static String route(Context ctx, String method, String path, String body) {
        Screen s = Screen.I;
        JSONObject in = new JSONObject();
        try {
            if (!body.trim().isEmpty()) in = new JSONObject(body);
        } catch (Throwable ignored) {
        }
        try {
            if (path.equals("/") || path.equals("/help")) return help();
            JSONObject health = new JSONObject();
            health.put("ok", true);
            health.put("screen_control", s != null);
            health.put("agent_running", Runner.running);
            health.put("app", s == null ? "" : s.foreground());
            if (path.equals("/health")) return health.toString();
            if (s == null) return err("screen control is off, turn on Freeslide screen control in accessibility settings");

            if (path.equals("/state")) {
                String text = s.dump();
                // The number of this read: a press made with element numbers from an older read is
                // refused instead of pressing whatever is in that position now.
                health.put("snapshot", s.readId());
                health.put("size", s.screenSize());
                health.put("elements", new JSONArray(s.elementsJson()));
                health.put("text", text);
                return health.toString();
            }
            if (path.equals("/shot")) {
                byte[] jpeg = s.screenshotJpeg(900, 60);
                JSONObject o = new JSONObject();
                o.put("ok", jpeg != null);
                if (jpeg != null) o.put("jpeg_base64", Base64.encodeToString(jpeg, Base64.NO_WRAP));
                else o.put("error", "screenshot failed, the screen may be off or locked");
                return o.toString();
            }
            String act = path.startsWith("/") ? path.substring(1) : path;
            boolean presses = act.equals("press") || act.equals("long") || act.equals("type");
            boolean acts = presses || act.equals("tap") || act.equals("enter")
                    || act.equals("swipe") || act.equals("drag") || act.equals("key");
            if (acts) {
                String label = "";
                if (presses) {
                    s.dump();
                    label = s.label(in.optInt("id", 0));
                } else if (act.equals("tap")) {
                    // A tap by coordinates used to reach the gate with an empty label, so tapping the
                    // Delete account button at its position was allowed while pressing its number was
                    // not. Read what is at the point first, then ask the same question.
                    s.dump();
                    label = s.at(in.optInt("x"), in.optInt("y"));
                }
                Guard.Decision d = Guard.check(label, s.foreground());
                if (d.verdict != Guard.Verdict.OK) {
                    return err("blocked: " + d.category + " (" + d.what + "). Nothing is watching this screen, so a headless call cannot do it. Run it as a task in the app, where it can ask.");
                }
                // The same ask-first rules a task obeys. Nothing is watching this screen, so anything
                // that would need a yes is refused here instead of being done without one. That is
                // deliberate: a press in a chat app, a send, or Enter is refused over HTTP.
                Safety.Verdict sv = Safety.of(act, s.foreground(), label, in.optString("text", ""));
                if (sv.group != Safety.Group.FREE) {
                    return err("blocked: " + sv.category + ". This needs your approval, and nothing is watching this screen. Run it as a task in the app, where it can ask.");
                }
            }
            if (path.equals("/tap")) return done("tap", s.tap(in.optInt("x"), in.optInt("y")));
            if (path.equals("/press")) {
                if (in.has("snapshot") && in.optInt("snapshot", -1) != s.readId()) {
                    return err("that element number came from an older read of the screen (snapshot "
                            + in.optInt("snapshot", -1) + ", now " + s.readId() + "). Read /state again and use its numbers.");
                }
                return text(s.press(in.optInt("id"), false));
            }
            if (path.equals("/long")) return text(s.press(in.optInt("id"), true));
            if (path.equals("/type")) return text(s.type(in.optInt("id", 0), in.optString("text", "")));
            if (path.equals("/swipe"))
                return done("swipe", s.swipe(in.optInt("x1"), in.optInt("y1"), in.optInt("x2"), in.optInt("y2"),
                        in.optLong("ms", 300)));
            if (path.equals("/drag"))
                return done("drag", s.drag(in.optInt("x1"), in.optInt("y1"), in.optInt("x2"), in.optInt("y2"),
                        in.optLong("ms", 1200)));
            if (path.equals("/scroll")) return text(s.scroll(in.optBoolean("down", true)));
            if (path.equals("/key")) return done("key", s.key(global(in.optString("name", "back"))));
            if (path.equals("/open")) return text(s.openApp(in.optString("package", "")));
            if (path.equals("/apps")) return text(s.apps(in.optString("query", "")));
            if (path.equals("/enter")) return text(s.enter());
            if (path.equals("/notifications")) return text(NotifSvc.ready() ? NotifSvc.dump() : "notification access is off");
            if (path.equals("/goal")) {
                String goal = in.optString("text", "").trim();
                if (goal.isEmpty()) return err("send {\"text\":\"what to do\"}");
                if (Runner.running) return err("a task is already running, send /stop first");
                SessionService.start(ctx, goal);
                return text("started: " + goal);
            }
            if (path.equals("/stop")) {
                Runner.stop();
                return text("stopped");
            }
            return err("no such endpoint, GET / for the list");
        } catch (Throwable t) {
            return err(t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private static int global(String name) {
        switch (name.toLowerCase(Locale.US)) {
            case "home":
                return AccessibilityService.GLOBAL_ACTION_HOME;
            case "recents":
                return AccessibilityService.GLOBAL_ACTION_RECENTS;
            case "notifications":
                return AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS;
            case "quick":
                return AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS;
            case "lock":
                return AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN;
            default:
                return AccessibilityService.GLOBAL_ACTION_BACK;
        }
    }

    private static String help() {
        return "{\"ok\":true,\"name\":\"freeslide\",\"auth\":\"Authorization: Bearer <token from the app>\","
                + "\"endpoints\":["
                + "\"GET /health\","
                + "\"GET /state  the app in front, the screen size, the numbered elements and the text tree\","
                + "\"GET /shot  a JPEG of the screen as base64\","
                + "\"POST /tap {x,y}\","
                + "\"POST /press {id}\","
                + "\"POST /long {id}\","
                + "\"POST /type {id,text}  id 0 means the field that has focus\","
                + "\"POST /enter\","
                + "\"POST /swipe {x1,y1,x2,y2,ms}\","
                + "\"POST /drag {x1,y1,x2,y2,ms}  press, hold and move: icons and widgets\","
                + "\"POST /scroll {down}\","
                + "\"POST /key {name: back|home|recents|notifications|quick|lock}\","
                + "\"POST /open {package}\","
                + "\"POST /apps {query}  find the package name of an installed app\","
                + "\"POST /notifications\","
                + "\"POST /goal {text}  hand the whole task to the on-device agent\","
                + "\"POST /stop\""
                + "],\"example\":\"curl -s -H \\\"Authorization: Bearer $TOKEN\\\" http://127.0.0.1:8765/state\"}";
    }

    private static String ok(JSONObject o) {
        return o.toString();
    }

    private static String done(String what, boolean worked) {
        return "{\"ok\":" + worked + ",\"did\":\"" + what + "\"}";
    }

    private static String text(String value) {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", true);
            o.put("result", value);
        } catch (Throwable ignored) {
        }
        return o.toString();
    }

    private static String err(String message) {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", false);
            o.put("error", message);
        } catch (Throwable ignored) {
        }
        return o.toString();
    }


    private static void reply(OutputStream out, int code, String body) throws Exception {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        String head = "HTTP/1.1 " + code + (code == 200 ? " OK" : " Unauthorized") + "\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
        out.write(b);
        out.flush();
    }

    private static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 16384) break;
        }
        if (c == -1 && b.size() == 0) return null;
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }
}
