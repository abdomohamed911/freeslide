import com.freeslide.Usage;

/** Reading the token count a provider reports, in either shape, or saying it did not report one. */
public class UsageTest {

    static int failed = 0;

    static void is(String what, int want, String json) {
        int got = Usage.tokensFrom(json);
        if (got != want) {
            System.out.println("FAIL " + what + ": wanted " + want + ", got " + got + " for " + json);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        is("OpenAI usage with a total", 42,
                "{\"choices\":[{\"message\":{\"content\":\"hi\"}}],\"usage\":{\"prompt_tokens\":30,\"completion_tokens\":12,\"total_tokens\":42}}");
        is("OpenAI usage without a total", 42,
                "{\"usage\":{\"prompt_tokens\":30,\"completion_tokens\":12}}");
        is("Gemini usageMetadata", 1234,
                "{\"candidates\":[],\"usageMetadata\":{\"promptTokenCount\":1000,\"totalTokenCount\":1234}}");
        is("a stream chunk with usage and no choices", 77,
                "{\"choices\":[],\"usage\":{\"prompt_tokens\":50,\"completion_tokens\":27,\"total_tokens\":77}}");
        is("a response with no usage at all", 0, "{\"choices\":[{\"message\":{\"content\":\"hi\"}}]}");
        is("an empty response", 0, "");
        is("a null response", 0, null);
        is("malformed text", 0, "not json at all");
        is("usage with a zero total", 0, "{\"usage\":{\"total_tokens\":0}}");

        if (!Usage.hasUsage("{\"usage\":{}}")) {
            System.out.println("FAIL a usage object is not seen");
            failed++;
        } else {
            System.out.println("ok a usage object is seen even when it is empty");
        }
        if (Usage.hasUsage("{\"choices\":[]}")) {
            System.out.println("FAIL a response without usage is seen as having it");
            failed++;
        } else {
            System.out.println("ok a response without usage is seen as having none");
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
