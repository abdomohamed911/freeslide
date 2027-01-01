package com.freeslide;

/**
 * Which socket is the live one.
 *
 * A resume closes the old socket and opens a new one. The old socket's close callback still arrives
 * afterwards, on its own thread, and it used to be treated as the current session dropping: it called
 * stop(), which set the socket to null while the new one was still opening, and the setup send then
 * threw a NullPointerException. That is what killed the call when another app came to the front.
 *
 * So a callback is only obeyed when the socket it belongs to is still the one in the field. Null is
 * never current: there is nothing to obey.
 */
public final class Sockets {

    private Sockets() {
    }

    public static boolean current(Object sock, Object field) {
        return sock != null && sock == field;
    }
}
