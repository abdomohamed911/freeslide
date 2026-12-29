import com.freeslide.Msg;
import com.freeslide.Outbound;

import java.util.ArrayList;
import java.util.List;

/**
 * The one boundary every payload to a model passes through.
 *
 * The test that matters: a sensitive value never appears in the bytes that would be sent. It is
 * asserted against the payload this class builds, which is the same payload Model and Decider send.
 */
public class OutboundTest {

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (ok) {
            System.out.println("ok " + what + ": " + detail);
        } else {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    /** The same digits written the way an Arabic keyboard writes them. */
    static String ar(String ascii) {
        StringBuilder sb = new StringBuilder();
        for (char c : ascii.toCharArray()) {
            sb.append(c >= '0' && c <= '9' ? (char) ('\u0660' + (c - '0')) : c);
        }
        return sb.toString();
    }

    /** The same digits written with Persian digits. */
    static String fa(String ascii) {
        StringBuilder sb = new StringBuilder();
        for (char c : ascii.toCharArray()) {
            sb.append(c >= '0' && c <= '9' ? (char) ('\u06f0' + (c - '0')) : c);
        }
        return sb.toString();
    }

    static void check(String what, boolean ok) {
        check(what, ok, ok ? "yes" : "no");
    }

    static List<Msg> one(String text) {
        List<Msg> l = new ArrayList<>();
        l.add(new Msg("user", text, null));
        return l;
    }

    public static void main(String[] a) {
        // 1. An ASCII card number never reaches the payload.
        {
            String text = "my card is 4111 1111 1111 1111 and it expires soon";
            Outbound.Payload p = Outbound.body("gemini-3.8-flash", one(text), false, 0);
            check("an ASCII card number is not in the payload", !p.json.contains("4111"), p.json);
            check("the rest of the sentence is still there", p.json.contains("and it expires soon"), "kept");
            check("the removal is counted", p.removed == 1, "removed " + p.removed);
            check("the payload says which model and that it does not stream",
                    p.json.contains("\"model\":\"gemini-3.8-flash\"") && p.json.contains("\"stream\":false"), "shape");
        }

        // 2. Arabic-Indic digits: what an Arabic keyboard writes.
        {
            String text = "الرقم " + ar("4111111111111111") + " خلاص";
            Outbound.Payload p = Outbound.body("m", one(text), false, 0);
            check("an Arabic-Indic card number is not in the payload", !p.json.contains(ar("4111")), p.json);
            check("Arabic-Indic digits are recognised as sensitive",
                    com.freeslide.Sensitive.hasSensitive(text), "recognised");
            check("the Arabic words around it are kept", p.json.contains("خلاص"), "kept");
        }

        // 3. Persian digits.
        {
            String text = "کارت " + fa("4111111111111111");
            check("a Persian card number is recognised as sensitive",
                    com.freeslide.Sensitive.hasSensitive(text), "recognised");
            Outbound.Payload p = Outbound.body("m", one(text), false, 0);
            check("a Persian card number is not in the payload", !p.json.contains(fa("4111")), p.json);
        }

        // 4. An Egyptian identity number in Arabic-Indic digits.
        {
            String text = "الرقم القومي " + ar("29001011234567");
            Outbound.Payload p = Outbound.body("m", one(text), false, 0);
            check("an Arabic-Indic identity number is not in the payload", !p.json.contains(ar("290010")), p.json);
        }

        // 5. A one-time code written with Arabic-Indic digits.
        {
            String text = "الكود " + ar("012345");
            Outbound.Payload p = Outbound.body("m", one(text), false, 0);
            check("a code in Arabic-Indic digits is not in the payload", !p.json.contains(ar("012345")), p.json);
        }

        // 6. Ordinary numbers survive: the filter must not eat the screen.
        {
            String text = "step 5 of 12, 3 buttons on the page, battery 42%";
            Outbound.Payload p = Outbound.body("m", one(text), false, 0);
            check("small ordinary numbers are kept", p.json.contains("step 5 of 12"), p.json);
            check("nothing was removed from ordinary text", p.removed == 0, "removed " + p.removed);
        }

        // 7. Every message is scrubbed, not only the last one.
        {
            List<Msg> msgs = new ArrayList<>();
            msgs.add(new Msg("system", "card on file 4111 1111 1111 1111", null));
            msgs.add(new Msg("user", "send it", null));
            Outbound.Payload p = Outbound.body("m", msgs, false, 0);
            check("a system message is scrubbed too", !p.json.contains("4111"), p.json);
            check("both messages are in the payload", p.json.contains("send it") && p.json.contains("card on file"), "two");
        }

        // 8. A screenshot is withheld when the screen text holds something sensitive.
        check("a picture may go when the screen is clean", Outbound.allowImage("settings, wifi, 2 items"));
        check("a picture does not go when the screen holds a card number",
                !Outbound.allowImage("card 4111 1111 1111 1111"));
        check("a picture does not go when the screen holds Arabic-Indic digits",
                !Outbound.allowImage("الرقم " + ar("4111111111111111")));

        // 9. The body is real JSON: a quote in the text does not break it.
        {
            Outbound.Payload p = Outbound.body("m", one("he said \"hello\" and \\ bye"), false, 0);
            check("quotes and backslashes are escaped", p.json.contains("\\\"hello\\\"") && p.json.contains("\\\\ bye"), p.json);
        }

        // 10. An attachment is carried, base64, next to its scrubbed text.
        {
            List<Msg> msgs = new ArrayList<>();
            msgs.add(new Msg("user", "card 4111 1111 1111 1111", new byte[] {1, 2, 3, 4}));
            Outbound.Payload p = Outbound.body("m", msgs, true, 60);
            check("the image is sent as a data url", p.json.contains("data:image/jpeg;base64,"), "image");
            check("the text next to it is scrubbed", !p.json.contains("4111"), p.json);
            check("streaming asks for the usage numbers", p.json.contains("\"include_usage\":true"), "usage");
            check("a max_tokens cap is carried when one is given", p.json.contains("\"max_tokens\":60"), "cap");
        }

        // 11. A voice clip is carried the same way.
        {
            List<Msg> msgs = new ArrayList<>();
            Msg m = new Msg("user", "listen", null);
            m.audio = new byte[] {9, 8, 7};
            msgs.add(m);
            Outbound.Payload p = Outbound.body("m", msgs, false, 0);
            check("the audio is sent as input_audio", p.json.contains("\"input_audio\""), "audio");
            check("the audio format is named", p.json.contains("\"format\":\"wav\""), "wav");
        }

        // 12. An empty or null list still builds a body the provider can read.
        {
            Outbound.Payload p = Outbound.body("m", null, false, 0);
            check("an empty message list is still valid JSON", p.json.startsWith("{") && p.json.endsWith("]}"), p.json);
            check("nothing was removed from nothing", p.removed == 0, "removed " + p.removed);
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
