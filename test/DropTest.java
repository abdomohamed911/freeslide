/**
 * On the owner's phone a resume succeeded, then the new socket's reader threw SocketException three seconds
 * later and the call ended. A dead connection is not a dead conversation.
 */
public class DropTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        ok(com.freeslide.Drop.transport("SocketException"), "a socket exception is the transport");
        ok(com.freeslide.Drop.transport("EOFException"), "an end of stream is the transport");
        ok(com.freeslide.Drop.transport("SSLException"), "a TLS failure is the transport");
        ok(com.freeslide.Drop.transport("Connection reset"), "a reset is the transport");
        ok(!com.freeslide.Drop.transport("closed"), "an ordinary close is not a transport failure");
        ok(!com.freeslide.Drop.transport("the model does not support live sessions"),
                "a model that cannot do live sessions is not resumed");
        ok(!com.freeslide.Drop.transport(""), "an empty reason is not resumed");

        // The device's own case: active, not already resuming, one resume used, a socket failure.
        ok(com.freeslide.Drop.resume("SocketException", true, false, 1), "the device's drop is resumed");
        ok(!com.freeslide.Drop.resume("SocketException", false, false, 1), "a closed call is not resumed");
        ok(!com.freeslide.Drop.resume("SocketException", true, true, 1), "a resume in flight owns the next attempt");
        ok(!com.freeslide.Drop.resume("SocketException", true, false, com.freeslide.Drop.MAX_RESUMES),
                "the bound on resumes holds, so a phone with no network cannot loop");
        ok(!com.freeslide.Drop.resume("closed", true, false, 0), "a plain close is never resumed");

        System.out.println("DropTest: " + checks + " checks ok");
    }
}
