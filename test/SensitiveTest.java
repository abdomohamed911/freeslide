/** The app's own refusal to type cards, identity numbers and one-time codes. */
import com.freeslide.Sensitive;

public class SensitiveTest {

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
        System.out.println("-- SensitiveTest");
        Sensitive.Kind k;

        k = Sensitive.classify("4242 4242 4242 4242", "Card number");
        check("a Visa test number is a card", k == Sensitive.Kind.CARD);
        k = Sensitive.classify("4242-4242-4242-4242", "Card number");
        check("the same number with dashes is still a card", k == Sensitive.Kind.CARD);
        k = Sensitive.classify("5555555555554444", "number");
        check("a Mastercard number in an unlabelled field is a card", k == Sensitive.Kind.CARD);

        k = Sensitive.classify("123456", "verification code");
        check("six digits in a code field is a code", k == Sensitive.Kind.CODE);
        k = Sensitive.classify("482913", "Enter the one-time code");
        check("six digits in a one-time code field is a code", k == Sensitive.Kind.CODE);

        k = Sensitive.classify("29807120101234", "National ID");
        check("fourteen digits in a national ID field is an identity number", k == Sensitive.Kind.ID);
        k = Sensitive.classify("A1234567", "Passport number");
        check("a passport number with a letter is not a plain number, so it is left alone",
                k == Sensitive.Kind.NONE);

        k = Sensitive.classify("3", "Quantity");
        check("a quantity is not sensitive", k == Sensitive.Kind.NONE);
        k = Sensitive.classify("hello", "Message");
        check("ordinary text is not sensitive", k == Sensitive.Kind.NONE);
        k = Sensitive.classify("2026", "Year");
        check("a year in a plain field is not a code", k == Sensitive.Kind.NONE);
        k = Sensitive.classify("", "Card number");
        check("nothing typed is not sensitive", k == Sensitive.Kind.NONE);
        k = Sensitive.classify("call me at 12345", "Message");
        check("text with letters in it is not a number at all", k == Sensitive.Kind.NONE);

        check("every kind has a sentence for the owner",
                !Sensitive.why(Sensitive.Kind.CARD).isEmpty()
                        && !Sensitive.why(Sensitive.Kind.ID).isEmpty()
                        && !Sensitive.why(Sensitive.Kind.CODE).isEmpty());
        check("and the ordinary kind has none", Sensitive.why(Sensitive.Kind.NONE).isEmpty());

        System.out.println();
        if (failed > 0) {
            System.out.println("SensitiveTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("SensitiveTest: " + passed + " passed, 0 failed");
    }
}
