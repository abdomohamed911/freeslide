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

    static void scrub(String what, String want, String text) {
        String got = com.freeslide.Sensitive.scrub(text);
        if (!want.equals(got)) {
            System.out.println("FAIL " + what + ": wanted \"" + want + "\", got \"" + got + "\"");
            failed++;
        } else {
            System.out.println("ok " + what + ": " + got);
        }
    }

    static String ar(String ascii) {
        StringBuilder sb = new StringBuilder();
        for (char c : ascii.toCharArray()) {
            sb.append(c >= '0' && c <= '9' ? (char) ('\u0660' + (c - '0')) : c);
        }
        return sb.toString();
    }

    static String fa(String ascii) {
        StringBuilder sb = new StringBuilder();
        for (char c : ascii.toCharArray()) {
            sb.append(c >= '0' && c <= '9' ? (char) ('\u06f0' + (c - '0')) : c);
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        // What leaves the phone is scrubbed. A filter, not a guarantee.
        scrub("a card number in a line is removed", "card [card removed] ok", "card 4111 1111 1111 1111 ok");
        scrub("an Egyptian identity number is removed", "id [id removed] here", "id 29801011234567 here");
        scrub("a plain number is left alone", "order 12345 shipped", "order 12345 shipped");
        scrub("text with nothing numeric is unchanged", "press the send button", "press the send button");
        scrub("a phone number is left alone", "call 01012345678", "call 01012345678");
        // Arabic-Indic and Persian digits: what an Arabic keyboard writes, and what a filter that only
        // knows ASCII cannot see.
        String arCard = ar("4111111111111111");
        String faCard = fa("4111111111111111");
        scrub("a card number in Arabic-Indic digits is removed", "[card removed]",
                arCard);
        scrub("a card number in Persian digits is removed", "[card removed]", faCard);
        scrub("an Egyptian identity number in Arabic-Indic digits is removed", "[id removed]",
                ar("29801011234567"));
        scrub("a code in Arabic-Indic digits is removed", "[code removed]", ar("012345"));
        String ordinary = "خطوة " + ar("5") + " من " + ar("12");
        scrub("an ordinary number in Arabic-Indic digits is left alone", ordinary, ordinary);
        check("hasSensitive sees an Arabic-Indic card number",
                com.freeslide.Sensitive.hasSensitive(arCard));
        check("hasSensitive sees a Persian card number",
                com.freeslide.Sensitive.hasSensitive(faCard));
        check("hasSensitive sees an Arabic-Indic identity number",
                com.freeslide.Sensitive.hasSensitive(ar("29801011234567")));
        check("hasSensitive leaves ordinary Arabic text alone",
                !com.freeslide.Sensitive.hasSensitive("افتح الإعدادات ثم اضغط على واي فاي"));
        check("digits are read the same in all three sets",
                com.freeslide.Sensitive.digitsForTest(ar("4111")) .equals("4111")
                        && com.freeslide.Sensitive.digitsForTest(fa("4111")).equals("4111"));
        check("a mixed number is still read as one number",
                com.freeslide.Sensitive.digitsForTest("4\u06611\u06f11").equals("41111"));

        if (!com.freeslide.Sensitive.hasSensitive("pay 4111 1111 1111 1111")) {
            System.out.println("FAIL a card number was not seen by hasSensitive");
            failed++;
        } else {
            System.out.println("ok hasSensitive sees a card number");
        }
        if (com.freeslide.Sensitive.hasSensitive("nothing here 42")) {
            System.out.println("FAIL plain text was reported as sensitive");
            failed++;
        } else {
            System.out.println("ok plain text is not sensitive");
        }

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
