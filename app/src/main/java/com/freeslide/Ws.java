package com.freeslide;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;

/**
 * A small WebSocket client: one TLS socket, text frames, no dependencies. Enough for the Live API,
 * which speaks JSON text frames and nothing else.
 */
public final class Ws {

    public interface Listener {
        void onText(String text);
        void onClosed(String why);
    }

    private final Object lock = new Object();
    private Socket sock;
    private InputStream in;
    private OutputStream out;
    private volatile boolean open = false;
    private volatile boolean closed = false;

    /** Connects to a wss:// address and returns true once the upgrade is accepted. */
    public boolean connect(String url, Listener listener) {
        try {
            String u = url;
            if (!u.startsWith("wss://")) return false;
            u = u.substring(6);
            int slash = u.indexOf('/');
            String host = slash < 0 ? u : u.substring(0, slash);
            String path = slash < 0 ? "/" : u.substring(slash);
            int colon = host.indexOf(':');
            int port = 443;
            if (colon > 0) {
                port = Integer.parseInt(host.substring(colon + 1));
                host = host.substring(0, colon);
            }

            // A socket made this way carries the host name (SNI) and checks the certificate against
            // it. The plain factory call did neither: no SNI to the server, and nothing checking that
            // the certificate belongs to the host we asked for.
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(null, null, null);
            SSLSocket s = (SSLSocket) tls.getSocketFactory().createSocket();
            s.connect(new java.net.InetSocketAddress(host, port), 15000);
            javax.net.ssl.SSLParameters params = s.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            params.setServerNames(java.util.Collections.singletonList(
                    new javax.net.ssl.SNIHostName(host)));
            s.setSSLParameters(params);
            s.startHandshake();
            Journal.line("live: tls to " + host + " is " + s.getSession().getProtocol());
            sock = s;
            in = new BufferedInputStream(s.getInputStream());
            out = s.getOutputStream();

            byte[] nonce = new byte[16];
            new SecureRandom().nextBytes(nonce);
            String key = Base64.getEncoder().encodeToString(nonce);
            String req = "GET " + path + " HTTP/1.1\r\n"
                    + "Host: " + host + "\r\n"
                    + "Upgrade: websocket\r\n"
                    + "Connection: Upgrade\r\n"
                    + "Sec-WebSocket-Key: " + key + "\r\n"
                    + "Sec-WebSocket-Version: 13\r\n"
                    + "\r\n";
            out.write(req.getBytes(StandardCharsets.UTF_8));
            out.flush();

            String status = readLine(in);
            if (status == null || !status.contains("101")) {
                Journal.line("live: websocket refused (" + (status == null ? "no answer" : status.trim()) + ")");
                close();
                return false;
            }
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                // headers, until the blank line
            }
            open = true;
            Journal.line("live: websocket open (" + status.trim() + ")");
            startReader(listener);
            return true;
        } catch (Throwable t) {
            Journal.line("live: connect failed: " + t.getClass().getSimpleName());
            close();
            return false;
        }
    }

    private static String readLine(InputStream in) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            int c;
            while ((c = in.read()) >= 0) {
                if (c == '\n') break;
                if (c != '\r') b.write(c);
                if (b.size() > 8000) break;
            }
            if (c < 0 && b.size() == 0) return null;
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    public boolean isOpen() {
        return open && !closed;
    }

    /** Sends one text frame, masked as a client must. */
    public boolean send(String text) {
        if (!isOpen() || text == null) return false;
        try {
            byte[] payload = text.getBytes(StandardCharsets.UTF_8);
            synchronized (lock) {
                out.write(0x81); // FIN + text
                int len = payload.length;
                if (len < 126) {
                    out.write(0x80 | len);
                } else if (len < 65536) {
                    out.write(0x80 | 126);
                    out.write((len >> 8) & 0xFF);
                    out.write(len & 0xFF);
                } else {
                    out.write(0x80 | 127);
                    for (int i = 7; i >= 0; i--) out.write((int) (((long) len >> (8 * i)) & 0xFF));
                }
                byte[] mask = new byte[4];
                new SecureRandom().nextBytes(mask);
                out.write(mask);
                byte[] masked = new byte[len];
                for (int i = 0; i < len; i++) masked[i] = (byte) (payload[i] ^ mask[i & 3]);
                out.write(masked);
                out.flush();
            }
            return true;
        } catch (Throwable t) {
            Journal.line("live: send failed: " + t.getClass().getSimpleName());
            close();
            return false;
        }
    }

    private void startReader(final Listener listener) {
        Thread t = new Thread(() -> {
            String why = "closed";
            try {
                while (isOpen()) {
                    int b0 = in.read();
                    if (b0 < 0) break;
                    int b1 = in.read();
                    if (b1 < 0) break;
                    boolean fin = (b0 & 0x80) != 0;
                    int opcode = b0 & 0x0F;
                    boolean masked = (b1 & 0x80) != 0;
                    long len = b1 & 0x7F;
                    if (len == 126) {
                        len = ((long) in.read() << 8) | in.read();
                    } else if (len == 127) {
                        len = 0;
                        for (int i = 0; i < 8; i++) len = (len << 8) | in.read();
                    }
                    byte[] mask = null;
                    if (masked) {
                        mask = new byte[4];
                        for (int i = 0; i < 4; i++) mask[i] = (byte) in.read();
                    }
                    if (len < 0 || len > 8_000_000L) break;
                    byte[] payload = new byte[(int) len];
                    int got = 0;
                    while (got < payload.length) {
                        int n = in.read(payload, got, payload.length - got);
                        if (n < 0) break;
                        got += n;
                    }
                    if (got < payload.length) break;
                    if (mask != null) {
                        for (int i = 0; i < payload.length; i++) payload[i] = (byte) (payload[i] ^ mask[i & 3]);
                    }
                    if (opcode == 0x8) {
                        // The close frame often carries the reason, which is how a refused key or model reads.
                        String detail = payload.length > 2
                                ? new String(payload, 2, payload.length - 2, StandardCharsets.UTF_8).trim() : "";
                        why = detail.isEmpty() ? "closed by the server" : detail;
                        break;
                    }
                    if (opcode == 0x9) { // ping
                        pong(payload);
                        continue;
                    }
                    if (opcode == 0xA) continue;
                    // Every frame is named in the log. A frame that arrives and is not recognised is
                    // the same as no frame at all from the outside, which is how a session can be
                    // refused without the app noticing.
                    Journal.line("live: frame opcode=" + opcode + " length=" + payload.length
                            + (fin ? "" : " (continued)"));
                    if (opcode == 0x1 || opcode == 0x2 || opcode == 0x0) {
                        String text = new String(payload, StandardCharsets.UTF_8);
                        if (fin) {
                            if (listener != null) listener.onText(text);
                        } else {
                            // A fragmented text message is rare here; join what arrives next.
                            StringBuilder joined = new StringBuilder(text);
                            while (true) {
                                int c0 = in.read();
                                if (c0 < 0) break;
                                int c1 = in.read();
                                boolean fin2 = (c0 & 0x80) != 0;
                                long l2 = c1 & 0x7F;
                                if (l2 == 126) l2 = ((long) in.read() << 8) | in.read();
                                else if (l2 == 127) {
                                    l2 = 0;
                                    for (int i = 0; i < 8; i++) l2 = (l2 << 8) | in.read();
                                }
                                byte[] p2 = new byte[(int) l2];
                                int g2 = 0;
                                while (g2 < p2.length) {
                                    int n = in.read(p2, g2, p2.length - g2);
                                    if (n < 0) break;
                                    g2 += n;
                                }
                                joined.append(new String(p2, StandardCharsets.UTF_8));
                                if (fin2) break;
                            }
                            if (listener != null) listener.onText(joined.toString());
                        }
                    }
                }
            } catch (Throwable err) {
                why = err.getClass().getSimpleName();
                Journal.line("live: reader threw " + why);
            } finally {
                Journal.line("live: reader stopped (" + why + ")");
                closed = true;
                open = false;
                if (listener != null) listener.onClosed(why);
            }
        }, "ws-reader");
        t.setDaemon(true);
        t.start();
        Journal.line("live: reader started");
    }

    private void pong(byte[] payload) {
        try {
            synchronized (lock) {
                out.write(0x8A);
                out.write(0x80 | payload.length);
                byte[] mask = new byte[]{1, 2, 3, 4};
                out.write(mask);
                for (int i = 0; i < payload.length; i++) out.write(payload[i] ^ mask[i & 3]);
                out.flush();
            }
        } catch (Throwable ignored) {
        }
    }

    public void close() {
        open = false;
        closed = true;
        try {
            if (sock != null) sock.close();
        } catch (Throwable ignored) {
        }
        sock = null;
    }
}
