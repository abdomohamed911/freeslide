import com.freeslide.Retry;

/** Waiting as long as the server asked, and no longer than the app will wait. */
public class RetryTest {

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

    public static void main(String[] args) {
        System.out.println("-- RetryTest");
        long now = 1_800_000_000_000L;

        check("no header falls back to the app's own backoff, never below a second",
                Retry.delayMs(null, 0, now) == 1_000L);
        check("the second retry waits longer", Retry.delayMs(null, 1, now) == 2700L);
        check("seconds are honoured", Retry.delayMs("30", 0, now) == 30_000L);
        check("a huge request is capped", Retry.delayMs("100000", 0, now) == 120_000L);
        check("a zero request still waits a little", Retry.delayMs("0", 0, now) == 1_000L);
        check("nonsense falls back to the backoff", Retry.delayMs("soon", 0, now) == 1_000L);

        // "Wed, 21 Oct 2026 07:28:00 GMT" is 1792567680000 ms.
        String date = "Wed, 21 Oct 2026 07:28:00 GMT";
        long ms = Retry.parse(date, 1_792_567_650_000L);
        check("the date form is read too (got " + ms + ")", ms == 30_000L);
        check("a date in the past means no wait", Retry.parse(date, 1_792_567_700_000L) == 0);

        System.out.println();
        if (failed > 0) {
            System.out.println("RetryTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("RetryTest: " + passed + " passed, 0 failed");
    }
}
