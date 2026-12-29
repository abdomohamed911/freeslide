import com.freeslide.Observation;

public class ObservationTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        Observation o = new Observation(7, 1000, 0, 1080, 2400, "com.whatsapp", 42);
        String line = o.line(1250);
        check("the id is in the line", line.contains("#7"), line);
        check("the age is in the line", line.contains("250 ms"), line);
        check("the size is in the line", line.contains("1080x2400"), line);
        check("the app is in the line", line.contains("com.whatsapp"), line);
        check("the count is in the line", line.contains("42 elements"), line);
        check("no rotation is not mentioned", !line.contains("rotated"), line);

        Observation turned = new Observation(8, 0, 90, 2400, 1080, "", 3);
        String t = turned.line(0);
        check("rotation is named", t.contains("rotated 90 degrees"), t);
        check("an empty app is left out", !t.contains(", ,"), t);

        check("young enough is not stale", !o.olderThan(1250, 5000), "olderThan");
        check("older than the limit is stale", o.olderThan(9000, 5000), "olderThan");
        check("exactly at the limit is not stale", !o.olderThan(6000, 5000), "olderThan");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
