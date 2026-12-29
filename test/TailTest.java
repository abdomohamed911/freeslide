/** Keeping the end of a log that grew too big, without losing whole lines or the marker. */
public class TailTest {

    private static int passed = 0, failed = 0;

    private static void check(String what, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + what);
        } else {
            failed++;
            System.out.println("  FAIL  " + what);
        }
    }

    private static String text(byte[] b) {
        return new String(b, java.nio.charset.StandardCharsets.UTF_8);
    }

    public static void main(String[] args) {
        System.out.println("-- TailTest");
        byte[] small = "10:00:01  one\n10:00:02  two\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        check("a log under the limit is left exactly as it was",
                java.util.Arrays.equals(small, com.freeslide.Tail.keep(small, 1000)));

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 500; i++) sb.append("10:00:00  screen control off (importance 100) #").append(i).append('\n');
        sb.append("10:12:00  live: session open on gemini-live-1\n");
        byte[] big = sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);

        byte[] kept = com.freeslide.Tail.keep(big, 400);
        String t = text(kept);
        check("the last line survives the cut", t.endsWith("live: session open on gemini-live-1\n"));
        check("the marker is on the first line", t.startsWith(com.freeslide.Tail.CUT + "\n"));
        String body = t.substring((com.freeslide.Tail.CUT + "\n").length());
        check("no half line at the cut: the first kept line starts with a time",
                body.startsWith("10:00:00  screen control off"));
        check("every kept line is a whole line", body.endsWith("\n"));
        check("nothing is longer than asked plus the marker",
                kept.length <= 400 + (com.freeslide.Tail.CUT + "\n").length());

        byte[] none = com.freeslide.Tail.keep(big, 0);
        check("a zero limit keeps nothing rather than everything", none.length == 0);
        check("an empty log stays empty", com.freeslide.Tail.keep(new byte[0], 100).length == 0);

        System.out.println();
        if (failed > 0) {
            System.out.println("TailTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("TailTest: " + passed + " passed, 0 failed");
    }
}
