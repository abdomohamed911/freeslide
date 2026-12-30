import com.freeslide.CreditFiles;
import com.freeslide.Credits;

/**
 * Every record is checked, strictly, before it is believed.
 *
 * A merged pair of records, a field written twice, an amount that is not a plain whole number, a
 * transaction with no id, and a kind this app does not write are all refused. A record nobody
 * understands must not be skipped: skipping it rebuilds a balance that looks clean and is not.
 */
public class LedgerTest {
    /** The day these records belong to, so the loader cannot read them against another today. */
    static final long NOW = java.time.ZonedDateTime.of(2026, 12, 29, 12, 0, 0, 0,
            java.time.ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (ok) {
            System.out.println("ok " + what + ": " + detail);
        } else {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    static final String GOOD = "{\"tx\":\"settle-1-1\",\"kind\":\"settle\",\"at\":1767000000000,"
            + "\"day\":\"2026-12-29\",\"id\":\"r1\",\"reservation\":\"r1\",\"model\":\"gemini-3.8-flash\","
            + "\"provider\":\"gemini\",\"credits\":12,\"microUsd\":1400000,\"source\":\"provider\","
            + "\"status\":\"confirmed\",\"why\":\"as reserved\",\"left\":880}";

    public static void main(String[] a) {
        check("a record this app writes is valid", CreditFiles.invalid(GOOD) == null,
                String.valueOf(CreditFiles.invalid(GOOD)));

        // Two records on one line is what a concatenated write looks like.
        check("two records run together are refused",
                reason(GOOD + GOOD).contains("run together"), reason(GOOD + GOOD));

        // The same field twice: which one is the amount?
        check("a field written twice is refused",
                reason(GOOD.replace("\"credits\":12", "\"credits\":12,\"credits\":99")).contains("twice"),
                reason(GOOD.replace("\"credits\":12", "\"credits\":12,\"credits\":99")));

        // An amount that is not a number, or not a whole number, or negative.
        check("an amount written as text is refused",
                reason(GOOD.replace("\"credits\":12", "\"credits\":\"12\"")).contains("credits"),
                reason(GOOD.replace("\"credits\":12", "\"credits\":\"12\"")));
        check("an amount with a fraction is refused",
                reason(GOOD.replace("\"credits\":12", "\"credits\":12.5")).contains("credits"),
                reason(GOOD.replace("\"credits\":12", "\"credits\":12.5")));
        check("a negative amount is refused",
                reason(GOOD.replace("\"credits\":12", "\"credits\":-12")).contains("credits"),
                reason(GOOD.replace("\"credits\":12", "\"credits\":-12")));
        check("money written as text is refused",
                reason(GOOD.replace("\"microUsd\":1400000", "\"microUsd\":\"1400000\"")).contains("money"),
                reason(GOOD.replace("\"microUsd\":1400000", "\"microUsd\":\"1400000\"")));
        check("a missing amount is refused",
                reason(GOOD.replace(",\"credits\":12", "")).contains("credits"),
                reason(GOOD.replace(",\"credits\":12", "")));

        // Structure.
        check("a record with no kind is refused", reason(GOOD.replace("\"kind\":\"settle\",", "")).contains("kind"),
                reason(GOOD.replace("\"kind\":\"settle\",", "")));
        check("a kind this app does not write is refused",
                reason(GOOD.replace("\"kind\":\"settle\"", "\"kind\":\"transfer\"")).contains("kind"),
                reason(GOOD.replace("\"kind\":\"settle\"", "\"kind\":\"transfer\"")));
        check("a transaction with no request id is refused",
                reason(GOOD.replace("\"id\":\"r1\",", "")).contains("id"),
                reason(GOOD.replace("\"id\":\"r1\",", "")));
        check("a record with no day is refused", reason(GOOD.replace("\"day\":\"2026-12-29\",", "")).contains("day"),
                reason(GOOD.replace("\"day\":\"2026-12-29\",", "")));
        check("a record with no time is refused", reason(GOOD.replace("\"at\":1767000000000,", "")).contains("time"),
                reason(GOOD.replace("\"at\":1767000000000,", "")));
        check("a record that is not an object is refused", reason("settle 12").length() > 0, reason("settle 12"));
        check("a record with no closing brace is refused", reason(GOOD.substring(0, 40)).length() > 0,
                reason(GOOD.substring(0, 40)));
        check("a record with an unquoted field name is refused",
                reason("{\"kind\":\"settle\",at:1,\"day\":\"2026-12-29\",\"credits\":1,\"microUsd\":0}").length() > 0,
                reason("{\"kind\":\"settle\",at:1,\"day\":\"2026-12-29\",\"credits\":1,\"microUsd\":0}"));

        // A refused record in the middle refuses the whole ledger; the same record at the end is a tear.
        {
            String good = "{\"kind\":\"settle\",\"id\":\"a\",\"at\":1,\"day\":\"2026-12-29\",\"credits\":10,\"microUsd\":0}";
            String bad = "{\"kind\":\"settle\",\"id\":\"b\",\"at\":2,\"day\":\"2026-12-29\",\"credits\":\"x\",\"microUsd\":0}";
            CreditFiles.Loaded mid = CreditFiles.load("", false, good + "\n" + bad + "\n" + good.replace("\"a\"", "\"c\"") + "\n", true, NOW);
            check("a malformed record in the middle refuses the load",
                    mid.kind == CreditFiles.Kind.REFUSED, "kind " + mid.kind);
            check("and it says which line", mid.why.contains("line 2"), mid.why);
            CreditFiles.Loaded last = CreditFiles.load("", false, good + "\n" + bad + "\n", true, NOW);
            check("the same record as the last one is treated as a tear, not corruption",
                    last.kind == CreditFiles.Kind.LEDGER, "kind " + last.kind);
        }

        // A whole valid ledger still loads.
        {
            CreditFiles.Loaded ok = CreditFiles.load("", false, GOOD + "\n", true, NOW);
            check("a valid ledger loads", ok.kind == CreditFiles.Kind.LEDGER, "kind " + ok.kind);
            check("and its charge is applied", ok.state != null && ok.state.paidMicroUsd == 1_400_000L,
                    ok.state == null ? "null" : "paid " + ok.state.paidMicroUsd);
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }

    static String reason(String line) {
        String r = CreditFiles.invalid(line);
        return r == null ? "" : r;
    }
}
