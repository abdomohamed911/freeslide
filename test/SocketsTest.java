/**
 * A resume closes the old socket and opens a new one; the old socket's close callback arrives late and
 * used to be taken as the live session dropping, which stopped the call and left the new socket null.
 */
public class SocketsTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        Object old = new Object();
        Object now = new Object();
        ok(!com.freeslide.Sockets.current(old, now), "an old socket is not the live one");
        ok(com.freeslide.Sockets.current(now, now), "the live socket is the live one");
        ok(!com.freeslide.Sockets.current(null, now), "no socket is never the live one");
        ok(!com.freeslide.Sockets.current(now, null), "a socket with nothing in the field is not live");
        ok(!com.freeslide.Sockets.current(null, null), "two nothings are not a live socket");
        System.out.println("SocketsTest: " + checks + " checks ok");
    }
}
