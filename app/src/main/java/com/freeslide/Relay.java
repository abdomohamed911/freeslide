package com.freeslide;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Dials out to the relay and keeps asking for work. Nothing listens on the phone, so this works
 * on mobile data behind any carrier NAT: the phone opens the connection, the relay answers.
 */
public final class Relay {

    private static volatile boolean running = false;
    private static volatile boolean connected = false;
    private static volatile String lastError = "";

    public static boolean running() {
        return running;
    }

    public static boolean connected() {
        return connected;
    }

    public static String lastError() {
        return lastError;
    }

    public static void start(Context c) {
        if (running) return;
        final Context ctx = c.getApplicationContext();
        running = true;
        Thread t = new Thread(() -> loop(ctx), "relay");
        t.setDaemon(true);
        t.start();
    }

    public static void stop() {
        running = false;
        connected = false;
    }

    private static void loop(Context ctx) {
        int backoff = 2000;
        while (running) {
            String base = Prefs.relayUrl();
            String key = Prefs.relayKey();
            if (base.isEmpty() || key.isEmpty()) {
                lastError = "no relay address or key";
                connected = false;
                sleep(5000);
                continue;
            }
            try {
                String query = "/phone/poll?state=" + Journal.state.name().toLowerCase()
                        + "&status=" + URLEncoder.encode(Journal.status == null ? "" : Journal.status, "UTF-8");
                String got = call(base + query, "GET", null, key, 40000);
                connected = true;
                lastError = "";
                backoff = 2000;
                if (got == null) continue;
                JSONObject o = new JSONObject(got);
                String id = o.optString("id", "");
                if (id.isEmpty() || id.equals("null")) continue;
                String action = o.optString("action", "");
                JSONObject args = o.optJSONObject("args");
                if (action.isEmpty()) continue;
                String result;
                try {
                    result = HttpApi.route(ctx, "POST", "/" + action, args == null ? "{}" : args.toString());
                } catch (Throwable t) {
                    result = "{\"ok\":false,\"error\":\"" + t.getClass().getSimpleName() + "\"}";
                }
                boolean ok = true;
                try {
                    ok = new JSONObject(result).optBoolean("ok", true);
                } catch (Throwable ignored) {
                }
                JSONObject back = new JSONObject();
                back.put("id", id);
                back.put("ok", ok);
                back.put("result", result.length() > 12000 ? result.substring(0, 12000) : result);
                call(base + "/phone/result", "POST", back.toString(), key, 20000);
            } catch (Throwable t) {
                connected = false;
                lastError = t.getClass().getSimpleName();
                Journal.line("relay: " + lastError + ", trying again");
                sleep(backoff);
                backoff = Math.min(backoff * 2, 20000);
            }
        }
        connected = false;
    }

    private static String call(String url, String method, String body, String key, int readTimeout) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(20000);
            c.setReadTimeout(readTimeout);
            c.setRequestProperty("Authorization", "Bearer " + key);
            c.setRequestProperty("X-Freeslide-AI", Prefs.aiKey());
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                OutputStream os = c.getOutputStream();
                os.write(body.getBytes("UTF-8"));
                os.flush();
                os.close();
            }
            int code = c.getResponseCode();
            if (code == 204) return null;
            InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            if (in == null) return null;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
            if (code == 401) throw new IllegalStateException("the relay refused the token");
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }
}
