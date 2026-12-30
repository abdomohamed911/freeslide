import com.freeslide.CreditFiles;
import com.freeslide.Credits;

import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Every kind of record the app writes, cut at every single byte.
 *
 * For each cut the ledger is loaded, recovered, appended to and loaded again, and the spent, held and
 * paid totals are asserted exactly: a cut record is either fully accounted for or it is held, and no
 * partial number ever becomes a total.
 */
public class TruncationTest {

    static int failed = 0;
    static int checks = 0;

    static void check(String what, boolean ok, String detail) {
        checks++;
        if (!ok) {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/CAIRO".replace("CAIRO", "Cairo")))
                .toInstant().toEpochMilli();
    }

    static final long T = at(2026, 12, 29, 12, 0);
    static final String DAY = "2026-12-29";

    static final String BASE = "{\"kind\":\"settle\",\"id\":\"base\",\"at\":" + T
            + ",\"day\":\"" + DAY + "\",\"credits\":10,\"microUsd\":0,\"source\":\"provider\",\"status\":\"confirmed\"}";

    static final String NEW = "{\"kind\":\"settle\",\"id\":\"new\",\"at\":" + (T + 1000)
            + ",\"day\":\"" + DAY + "\",\"credits\":5,\"microUsd\":0,\"source\":\"provider\",\"status\":\"confirmed\"}";

    /** One record, and what it adds to the spent, the held and the paid totals when it is whole. */
    static final class Case {
        final String name;
        final String record;
        final int spent;
        final int held;
        final long paid;

        Case(String name, String record, int spent, int held, long paid) {
            this.name = name;
            this.record = record;
            this.spent = spent;
            this.held = held;
            this.paid = paid;
        }
    }

    /** The kinds whose amounts are counted when they are still readable. */
    static boolean isTransaction(String name) {
        return name.equals("reserve") || name.equals("settle confirmed") || name.equals("settle unconfirmed")
                || name.equals("resolve up") || name.equals("resolve down");
    }

    static String head(String kind, String id) {
        return "{\"kind\":\"" + kind + "\""
                + (id == null ? "" : ",\"id\":\"" + id + "\"")
                + ",\"at\":" + T + ",\"day\":\"" + DAY + "\"";
    }

    static Case[] cases() {
        return new Case[] {
                new Case("reserve", head("reserve", "r1") + ",\"model\":\"m\",\"provider\":\"\","
                        + "\"credits\":40,\"microUsd\":0,\"source\":\"estimate\",\"why\":\"model call\"}", 0, 40, 0),
                new Case("settle confirmed", head("settle", "s1") + ",\"model\":\"m\",\"provider\":\"\","
                        + "\"credits\":12,\"microUsd\":0,\"source\":\"provider\",\"status\":\"confirmed\"}", 12, 0, 0),
                new Case("settle unconfirmed", head("settle", "s2") + ",\"model\":\"m\",\"provider\":\"\","
                        + "\"credits\":12,\"microUsd\":0,\"source\":\"unconfirmed\",\"status\":\"pending\"}", 12, 0, 0),
                new Case("resolve up", head("resolve", "s3") + ",\"provider\":\"\","
                        + "\"credits\":5,\"microUsd\":0,\"source\":\"provider\",\"status\":\"confirmed\"}", 5, 0, 0),
                new Case("resolve down", head("resolve", "s4") + ",\"provider\":\"\","
                        + "\"credits\":-30,\"microUsd\":0,\"source\":\"provider\",\"status\":\"confirmed\"}", -30, 0, 0),
                new Case("refund", head("refund", "f1") + ",\"model\":\"m\",\"provider\":\"\","
                        + "\"credits\":0,\"microUsd\":0,\"source\":\"none\",\"status\":\"refunded\"}", 0, 0, 0),
                new Case("recovered", head("recovered", "v1") + ",\"model\":\"m\",\"provider\":\"\","
                        + "\"credits\":40,\"microUsd\":0,\"source\":\"unconfirmed\",\"status\":\"pending\"}", 0, 0, 0),
                new Case("pending", head("pending", "p1") + ",\"model\":\"m\",\"provider\":\"\","
                        + "\"credits\":40,\"microUsd\":0,\"source\":\"unconfirmed\",\"status\":\"pending\"}", 0, 0, 0),
                new Case("hold", head("hold", null) + ",\"scope\":\"both\",\"credits\":0,\"microUsd\":0,"
                        + "\"provider\":\"\",\"why\":\"unknown amount\"}", 0, 0, 0),
                new Case("hold_released", head("hold_released", null) + ",\"scope\":\"day\",\"credits\":0,"
                        + "\"microUsd\":0,\"provider\":\"\",\"why\":\"released\"}", 0, 0, 0),
                new Case("day_closed", head("day_closed", null) + ",\"credits\":10,\"microUsd\":0,"
                        + "\"source\":\"local\",\"why\":\"closed\"}", 0, 0, 0),
                new Case("day_opened", head("day_opened", null) + ",\"credits\":0,\"microUsd\":0,"
                        + "\"source\":\"local\",\"why\":\"opened\"}", 0, 0, 0),
                new Case("month_closed", head("month_closed", null) + ",\"credits\":0,\"microUsd\":0,"
                        + "\"source\":\"local\",\"why\":\"closed\"}", 0, 0, 0),
                new Case("reserve_refused", head("reserve_refused", "x1") + ",\"model\":\"m\",\"provider\":\"\","
                        + "\"credits\":40,\"microUsd\":0,\"source\":\"local\",\"why\":\"no credits\"}", 0, 0, 0),
                new Case("settle_refused", head("settle_refused", "x2") + ",\"provider\":\"\","
                        + "\"credits\":12,\"microUsd\":0,\"source\":\"local\",\"why\":\"twice\"}", 0, 0, 0),
                new Case("allowance_changed", head("allowance_changed", null) + ",\"credits\":1000,"
                        + "\"microUsd\":0,\"source\":\"local\",\"why\":\"now 1000\"}", 0, 0, 0),
                new Case("paid_switched", head("paid_switched", null) + ",\"credits\":0,\"microUsd\":0,"
                        + "\"source\":\"local\",\"why\":\"paid on\"}", 0, 0, 0),
                new Case("cap_changed", head("cap_changed", null) + ",\"credits\":0,\"microUsd\":5000000,"
                        + "\"source\":\"local\",\"why\":\"cap 500\"}", 0, 0, 0),
                new Case("clock_backwards", head("clock_backwards", null) + ",\"credits\":0,\"microUsd\":0,"
                        + "\"source\":\"seen\",\"why\":\"clock moved back\"}", 0, 0, 0),
                new Case("day_refused", head("day_refused", null) + ",\"credits\":10,\"microUsd\":0,"
                        + "\"source\":\"local\",\"why\":\"earlier day\"}", 0, 0, 0),
        };
    }

    public static void main(String[] a) {
        for (Case c : cases()) {
            String rec = c.record;
            int refused = 0;
            int wrongTotals = 0;
            int recoveredWrong = 0;
            int appendedWrong = 0;
            int firstWrong = -1;
            for (int i = 0; i <= rec.length(); i++) {
                String frag = rec.substring(0, i);
                String led = BASE + "\n" + frag + "\n";
                CreditFiles.Loaded r = CreditFiles.load("", false, led, true, T);
                if (r.kind != CreditFiles.Kind.LEDGER || r.state == null) {
                    refused++;
                    if (firstWrong < 0) firstWrong = i;
                    continue;
                }
                boolean whole = i == rec.length();
                // A cut record is counted in full only when everything that decides its amount and its
                // request is still readable: a complete id, a complete credits and a complete microUsd.
                boolean counted = whole || (isTransaction(c.name)
                        && com.freeslide.CreditFiles.textComplete(frag, "id")
                        && com.freeslide.CreditFiles.numberComplete(frag, "credits")
                        && com.freeslide.CreditFiles.numberComplete(frag, "microUsd"));
                int rawSpent = 10 + (counted ? c.spent : 0);
                int wantSpent = Math.max(0, rawSpent);                 // the balance never goes negative
                int wantHeld = counted ? c.held : 0;
                long wantPaid = counted ? c.paid : 0;
                if (r.state.spentToday != wantSpent || r.state.reservedToday != wantHeld
                        || r.state.paidMicroUsd != wantPaid) {
                    wrongTotals++;
                    if (firstWrong < 0) {
                        firstWrong = i;
                        System.out.println("  at byte " + i + ": spent " + r.state.spentToday + "/" + wantSpent
                                + " held " + r.state.reservedToday + "/" + wantHeld
                                + " paid " + r.state.paidMicroUsd + "/" + wantPaid);
                    }
                }
                // Recovery settles what is held at its estimate, and never charges a hold.
                final long[] clock = {T + 60L * 1000};
                Credits k = new Credits(r.state, () -> clock[0], json -> true);
                k.applySettings(1000, true, 500);
                k.recover(0);
                if (k.spentToday() != wantSpent + wantHeld) {
                    recoveredWrong++;
                    if (firstWrong < 0) firstWrong = i;
                }
                // An append onto a repaired ledger, then a reload: the new record counts once.
                CreditFiles.Append plan = CreditFiles.beforeAppend(led, NEW, T + 2000);
                String after = plan.refuse ? null : (plan.text != null ? plan.text : led + NEW + "\n");
                if (after == null) {
                    appendedWrong++;
                    continue;
                }
                CreditFiles.Loaded back = CreditFiles.load("", false, after, true, T);
                // A reservation is still a reservation after the reload: it is held, not charged.
                if (back.kind != CreditFiles.Kind.LEDGER || back.state == null
                        || back.state.spentToday != Math.max(0, rawSpent + 5)) {
                    appendedWrong++;
                    if (firstWrong < 0) firstWrong = i;
                }
            }
            check(c.name + ": never refused", refused == 0, refused + " refusals, first at byte " + firstWrong);
            check(c.name + ": exact totals at every cut", wrongTotals == 0,
                    wrongTotals + " wrong, first at byte " + firstWrong);
            check(c.name + ": recovery never invents a charge", recoveredWrong == 0,
                    recoveredWrong + " wrong, first at byte " + firstWrong);
            check(c.name + ": append then reload counts once", appendedWrong == 0,
                    appendedWrong + " wrong, first at byte " + firstWrong);
        }
        System.out.println(checks + " checks");
        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
