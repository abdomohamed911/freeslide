package com.freeslide;

import java.net.URI;

/**
 * Whether a URL is Google's Gemini Developer API endpoint, decided by parsing it rather than by looking
 * for its name inside the string.
 *
 * "Contains the host" is how a proxy at generativelanguage.googleapis.com.attacker.test, or a URL with
 * the host in its path, or user-info trickery, gets treated as Google's own endpoint. This accepts only
 * https, the exact host, no user-info, and no port other than the default or 443.
 */
public final class Endpoints {

    public static final String HOST = "generativelanguage.googleapis.com";

    public static boolean isGoogleDeveloperApi(String url) {
        if (url == null) return false;
        String s = url.trim();
        if (s.isEmpty()) return false;
        URI u;
        try {
            u = new URI(s);
        } catch (Throwable t) {
            return false;
        }
        if (!"https".equalsIgnoreCase(u.getScheme())) return false;
        if (u.getUserInfo() != null) return false;
        if (!HOST.equalsIgnoreCase(u.getHost())) return false;
        int port = u.getPort();
        return port == -1 || port == 443;
    }

    private Endpoints() {
    }
}
