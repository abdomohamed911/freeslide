import com.freeslide.Aliases;

import java.util.List;

/** The names people say, in Egyptian Arabic and English. */
public class AliasesTest {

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
        System.out.println("-- AliasesTest");

        List<String> w = Aliases.namesFor("الواتس");
        check("the said name comes first", "الواتس".equals(w.get(0)));
        check("and it brings whatsapp with it", w.contains("whatsapp"));
        check("saying the English name brings the Arabic ones",
                Aliases.namesFor("WhatsApp").contains("واتساب"));
        check("spaces and case do not matter",
                Aliases.namesFor(" What sApp ").contains("واتساب"));

        check("telegram by its Arabic name", Aliases.namesFor("تلجرام").contains("telegram"));
        check("maps by the Egyptian word", Aliases.namesFor("خرايط").contains("maps"));
        check("settings in Arabic", Aliases.namesFor("الاعدادات").contains("settings"));
        check("an unknown name comes back alone", Aliases.namesFor("برنامجغريب").size() == 1);
        check("nothing said is nothing", Aliases.namesFor("").isEmpty());
        check("and null is nothing", Aliases.namesFor(null).isEmpty());
        check("the English name for a message", "whatsapp".equals(Aliases.canonical("الواتس")));
        check("an unknown name is returned as said", "برنامجغريب".equals(Aliases.canonical("برنامجغريب")));

        System.out.println();
        if (failed > 0) {
            System.out.println("AliasesTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("AliasesTest: " + passed + " passed, 0 failed");
    }
}
