package com.freeslide;

/**
 * Which addresses this app will fetch, and where it will follow them to.
 *
 * The report's finding: an address that is not HTTPS can be tampered with on the way, and a redirect
 * can quietly move a reader from a safe address to an unsafe one. The app's own network settings say
 * cleartext is not allowed, and this is the same rule where the addresses are actually used: HTTPS or
 * nothing, on every hop, not only the first.
 */
public final class Urls {

    private Urls() {
    }

    /** Why this address will not be fetched, or null when it is fine. */
    public static String refuse(String url) {
        if (url == null || url.trim().isEmpty()) return "the address is empty";
        String u = url.trim();
        String lower = u.toLowerCase();
        if (lower.startsWith("https://")) {
            return u.length() > "https://".length() ? null : "the address has no host";
        }
        if (lower.startsWith("http://")) return "the address is not HTTPS";
        int colon = lower.indexOf(':');
        if (colon > 0 && colon < 12) return "the address is not a web address";
        return "the address is not HTTPS";
    }

    /**
     * Where a redirect points, made absolute against the address that was asked for, and only if the
     * result is HTTPS. Null means the redirect will not be followed.
     */
    public static String redirect(String location, String from) {
        if (location == null || location.trim().isEmpty()) return null;
        String l = location.trim();
        String target;
        if (l.toLowerCase().startsWith("https://") || l.toLowerCase().startsWith("http://")) {
            target = l;
        } else if (l.startsWith("//")) {
            target = "https:" + l;
        } else if (l.startsWith("/")) {
            String base = host(from);
            if (base == null) return null;
            target = "https://" + base + l;
        } else {
            // A relative path: keep everything up to the last slash of the page asked for.
            int slash = from == null ? -1 : from.lastIndexOf('/');
            if (slash <= "https://".length()) return null;
            target = from.substring(0, slash + 1) + l;
        }
        return refuse(target) == null ? target : null;
    }

    private static String host(String url) {
        if (url == null) return null;
        String u = url.trim();
        int i = u.indexOf("://");
        if (i < 0) return null;
        int start = i + 3;
        int end = start;
        while (end < u.length() && u.charAt(end) != '/' && u.charAt(end) != '?'
                && u.charAt(end) != '#' && u.charAt(end) != ':') {
            end++;
        }
        return end > start ? u.substring(start, end) : null;
    }
}
