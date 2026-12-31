import com.freeslide.Grounded;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * What happens when Google does not answer: 404, 403, 429, 500 and a timeout.
 *
 * The failure this guards: a provider error body reaches the chat. The owner would see JSON, or a
 * message field, instead of a sentence. These run against a real socket through the same call the app
 * makes, not against the parser alone, so the status handling and the body handling are both exercised.
 */
public class GroundedStatusTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static ServerSocket server;
    static volatile int code = 200;
    static volatile boolean hang = false;
    static volatile String streamBody = "";

    public static void main(String[] args) throws Exception {
        server = new ServerSocket(0);
        Thread t = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket s = server.accept()) {
                    InputStream in = s.getInputStream();
                    byte[] buf = new byte[4096];
                    in.read(buf);
                    if (hang) {
                        Thread.sleep(4000);
                        continue;
                    }
                    String body = streamBody.isEmpty()
                            ? "{\"error\":{\"code\":" + code + ",\"message\":\"API key not valid. Please pass a valid API key.\"}}"
                            : streamBody;
                    String head = "HTTP/1.1 " + code + " X\r\nContent-Type: application/json\r\nContent-Length: "
                            + body.getBytes(StandardCharsets.UTF_8).length + "\r\nConnection: close\r\n\r\n";
                    OutputStream out = s.getOutputStream();
                    out.write(head.getBytes(StandardCharsets.UTF_8));
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                } catch (Throwable ignored) {
                }
            }
        }, "fake-google");
        t.setDaemon(true);
        t.start();
        Grounded.endpointOverride = "http://127.0.0.1:" + server.getLocalPort() + "/v1beta/models/";

        for (int status : new int[]{404, 403, 429, 500}) {
            code = status;
            streamBody = "";
            hang = false;
            Grounded.Result r = Grounded.ask("key", "what is Barcelona's last match", "", "2026-12-31", 4000, null);
            ok(r.status == status, "the status is read back: " + status);
            ok(!r.ok(), "a " + status + " is not an ok answer");
            ok(Grounded.text(r.body).isEmpty(), "no text comes out of a " + status + " error body");
            ok(Grounded.sources(r.body).isEmpty(), "and no sources either, from a " + status);
            String said = Grounded.plainRefusal(r);
            ok(!said.isEmpty(), "a " + status + " gets a sentence");
            ok(!said.contains("{") && !said.contains("}") && !said.contains("\""),
                    "the sentence for a " + status + " carries no JSON");
            ok(!said.toLowerCase().contains("api key not valid"), "and none of the provider's words");
        }
        ok(Grounded.plainRefusal(newStatus(404)).equals("live Google search unavailable"),
                "a 404 says the live Google search is unavailable");
        ok(Grounded.gone(newStatus(404)), "a 404 is remembered as the path being gone");
        ok(!Grounded.gone(newStatus(429)), "a 429 is not");

        // A timeout: the socket never answers.
        hang = true;
        code = 200;
        streamBody = "";
        Grounded.Result timedOut = Grounded.ask("key", "q", "", "2026-12-31", 900, null);
        ok(timedOut.status == 0, "a hanging server times out rather than waiting");
        ok(!timedOut.ok(), "and that is not an answer");
        ok(Grounded.text(timedOut.body).isEmpty(), "with no text");
        ok(Grounded.plainRefusal(timedOut).contains("did not answer in time"), "and a sentence that says so");
        hang = false;

        // A stream that carries an error chunk must not hand its words to the bubble.
        code = 200;
        streamBody = "data: {\"error\":{\"code\":500,\"message\":\"internal\"}}\n\n";
        StringBuilder seen = new StringBuilder();
        Grounded.Result streamed = Grounded.askStream("key", "q", "", "2026-12-31", 4000, seen::append, null);
        ok(!streamed.ok(), "a stream that only carries an error is not an ok answer");
        ok(Grounded.text(streamed.body).isEmpty(), "and it leaves no text behind");
        ok(!seen.toString().contains("{"), "and nothing JSON reached the sink that draws the bubble");

        server.close();
        Grounded.endpointOverride = "";

        // The screen path uses the sentence, and the dead endpoint is remembered rather than retried.
        String model = Files.readString(Path.of("app/src/main/java/com/freeslide/Model.java"), StandardCharsets.UTF_8);
        ok(model.contains("Prefs.groundedDead()"), "a dead endpoint is not tried again");
        ok(model.contains("Prefs.setGroundedDead(true)"), "and the 404 is what sets it");
        ok(model.contains("g.text = r.ok() ? Grounded.text(r.body) : \"\""),
                "the chat text comes from a real 200 only");
        String main = Files.readString(Path.of("app/src/main/java/com/freeslide/MainActivity.java"), StandardCharsets.UTF_8);
        ok(main.contains("\"live Google search unavailable\""), "the answer says live Google search unavailable");
        ok(main.contains("g.dead"), "and says it only when the path is gone");

        System.out.println("  ok    no answer path hands a provider body to the chat: 404, 403, 429, 500, timeout, error in a stream");
        System.out.println("        " + checks + " checks");
    }

    static Grounded.Result newStatus(int status) {
        Grounded.Result r = new Grounded.Result();
        r.status = status;
        return r;
    }
}
