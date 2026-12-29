package com.freeslide;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * The one boundary every payload to a model provider passes through.
 *
 * There used to be two ways to build a request body, one in Model and one in Decider, and the screen
 * text was scrubbed at the place it was collected instead of at the place it left. That left the chat
 * history, the plan prompt, the triage prompt, tool results and the second opinion going out as they
 * were. This class is now the only thing that turns a list of messages into the bytes that are sent,
 * and it scrubs every piece of text on the way through.
 *
 * What it does not do: it cannot see inside an image or an audio clip. A screenshot is withheld at the
 * place that has the screen text (Runner and Live ask {@link #allowImage}), and the reports say plainly
 * that content visible only in pixels is not detected.
 *
 * Deliberately plain Java, so test.sh can prove that a card number never appears in the payload this
 * builds, rather than proving it about a copy of the code.
 */
public final class Outbound {

    /** A body ready to send, and what had to be taken out to make it. */
    public static final class Payload {
        public final String json;
        /** How many pieces of text lost something on the way out. */
        public final int removed;
        /** How many attachments were dropped because their text was sensitive. */
        public final int dropped;

        Payload(String json, int removed, int dropped) {
            this.json = json;
            this.removed = removed;
            this.dropped = dropped;
        }

        public byte[] bytes() {
            return json.getBytes(StandardCharsets.UTF_8);
        }
    }

    private Outbound() {
    }

    /**
     * The request body, with every message scrubbed first.
     *
     * @param stream     true for a streamed answer, which also asks for the usage numbers
     * @param maxTokens  0 for the provider's default, otherwise a cap on the answer
     */
    public static Payload body(String model, List<Msg> msgs, boolean stream, int maxTokens) {
        int removed = 0;
        int dropped = 0;
        StringBuilder sb = new StringBuilder(256);
        sb.append("{\"model\":").append(quote(model == null ? "" : model));
        sb.append(",\"stream\":").append(stream);
        if (stream) {
            // Without this an OpenAI-compatible stream never reports usage, and every request would
            // stay an estimate. Asking for it is the only way to settle a stream at a real number.
            sb.append(",\"stream_options\":{\"include_usage\":true}");
        }
        if (maxTokens > 0) sb.append(",\"max_tokens\":").append(maxTokens);
        sb.append(",\"messages\":[");
        if (msgs != null) {
            boolean first = true;
            for (Msg m : msgs) {
                if (m == null) continue;
                String clean = Sensitive.scrub(m.text);
                if (m.text != null && !m.text.equals(clean)) removed++;
                if (!first) sb.append(',');
                first = false;
                sb.append("{\"role\":").append(quote(m.role == null ? "user" : m.role));
                boolean audio = m.audio != null && m.audio.length > 0;
                boolean image = !audio && m.image != null && m.image.length > 0;
                if (audio || image) {
                    sb.append(",\"content\":[{\"type\":\"text\",\"text\":").append(quote(clean)).append('}');
                    if (audio) {
                        sb.append(",{\"type\":\"input_audio\",\"input_audio\":{\"data\":")
                                .append(quote(base64(m.audio)))
                                .append(",\"format\":\"wav\"}}");
                    } else {
                        sb.append(",{\"type\":\"image_url\",\"image_url\":{\"url\":")
                                .append(quote("data:image/jpeg;base64," + base64(m.image)))
                                .append("}}");
                    }
                    sb.append(']');
                } else {
                    sb.append(",\"content\":").append(quote(clean));
                }
                sb.append('}');
            }
        }
        sb.append("]}");
        return new Payload(sb.toString(), removed, dropped);
    }

    /** One piece of text, scrubbed, with the count of what was taken out. */
    public static String text(String in, int[] removed) {
        String clean = Sensitive.scrub(in);
        if (in != null && !in.equals(clean) && removed != null && removed.length > 0) removed[0]++;
        return clean;
    }

    /** A copy of the messages with every text scrubbed; images and audio are left as they are. */
    public static List<Msg> msgs(List<Msg> in) {
        List<Msg> out = new ArrayList<>();
        if (in == null) return out;
        for (Msg m : in) {
            if (m == null) continue;
            Msg copy = new Msg(m.role, Sensitive.scrub(m.text), m.image);
            copy.audio = m.audio;
            out.add(copy);
        }
        return out;
    }

    /**
     * Whether a picture may go with this turn.
     *
     * A picture cannot be read by this class, so the rule is the one he gave: when the screen text
     * itself holds something sensitive, the picture of that screen does not go. It is a refusal to
     * send, not a promise that the picture is clean.
     */
    public static boolean allowImage(String screenText) {
        return !Sensitive.hasSensitive(screenText);
    }

    static String base64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    /** A JSON string, escaped. Our own, so this class needs nothing but the JDK. */
    static String quote(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}
