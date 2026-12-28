package com.freeslide;

import java.nio.charset.StandardCharsets;

/**
 * Comparing a token that arrived over the network with the one on this phone.
 *
 * Plain Java so it can be tested without a phone. The comparison takes the same time whether the
 * first character is wrong or the last, and whether the guess is short or long: a comparison that
 * stops early tells an attacker where it stopped.
 */
public final class Token {

    private Token() {
    }

    public static boolean same(String given, String expected) {
        if (given == null || expected == null) return false;
        byte[] a = given.getBytes(StandardCharsets.UTF_8);
        byte[] b = expected.getBytes(StandardCharsets.UTF_8);
        int diff = a.length ^ b.length;
        int n = Math.max(a.length, b.length);
        for (int i = 0; i < n; i++) {
            byte x = i < a.length ? a[i] : 0;
            byte y = i < b.length ? b[i] : 0;
            diff |= x ^ y;
        }
        return diff == 0;
    }
}
