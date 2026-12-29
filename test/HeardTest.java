import com.freeslide.Heard;

/** Stop, break-in and echo, in the words an Egyptian speaker would actually use. */
public class HeardTest {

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
        System.out.println("-- HeardTest");

        check("plain stop", Heard.stop("توقف"));
        check("stop with a call word in front", Heard.stop("يا فري سلايد توقف"));
        check("a greeting alone is not a stop", !Heard.stop("يا"));
        check("a sentence with stop inside is not a stop", !Heard.stop("توقف عن الكلام ده وقول لي ايه اللي حصل"));
        check("English stop", Heard.stop("stop"));
        check("everyday Egyptian stop", Heard.stop("خلاص"));
        check("kefaya", Heard.stop("كفاية"));
        check("nothing heard is not a stop", !Heard.stop(""));

        check("a call word means it is for us", Heard.breaksIn("يا فري سلايد افتح النت"));
        check("a request ending means it is for us", Heard.breaksIn("افتح الواتس لو سمحت"));
        check("talking to someone else is not for us", !Heard.breaksIn("ممكن تعطيني المفتاح"));
        check("an ordinary remark is not for us", !Heard.breaksIn("الجو حر النهاردة"));

        String spoken = "فتحت الواتساب وبعت الرسالة";
        check("our own words heard back are dropped",
                Heard.without("فتحت الواتساب وبعت الرسالة", spoken).isEmpty());
        check("our own words plus the owner's stop keeps the stop",
                Heard.stop(Heard.without("فتحت الواتساب وبعت الرسالة توقف", spoken)));
        String owner = "قول لي كام الساعة";
        check("the owner's own words survive", !Heard.without(owner, spoken).isEmpty());
        check("nothing spoken means nothing is dropped", owner.equals(Heard.without(owner, "")));
        check("silence is not an interruption", Heard.without("", spoken).isEmpty());

        System.out.println();
        if (failed > 0) {
            System.out.println("HeardTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("HeardTest: " + passed + " passed, 0 failed");
    }
}
