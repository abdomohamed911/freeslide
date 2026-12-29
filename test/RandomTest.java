import com.freeslide.Credits;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Random sequences of real operations, with crashes in the middle of them.
 *
 * After every single step the ledger is replayed and compared with the state in memory, and every few
 * steps the process is thrown away and rebuilt from the replay alone, as a restart would. Across all of
 * it, no request is ever charged twice and no request that was refunded is charged at all.
 */
public class RandomTest {

    static int failed = 0;
    static int steps = 0;

    static void check(String what, boolean ok, String detail) {
        steps++;
        if (!ok) {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    static final class Clock implements Credits.Clock {
        long now;

        Clock(long start) {
            now = start;
        }

        public long nowMs() {
            return now;
        }
    }

    static final class Book implements Credits.Ledger {
        final List<String> lines = new ArrayList<>();

        public boolean append(String json) {
            lines.add(json);
            return true;
        }
    }

    static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli();
    }

    static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    public static void main(String[] a) {
        for (int seed = 1; seed <= 12; seed++) {
            Clock c = new Clock(at(2026, 12, 29, 8, 0));
            Book b = new Book();
            Credits k = new Credits(new Credits.State(), c, b);
            k.applySettings(1000, true, 500);
            Random rnd = new Random(seed);
            List<String> open = new ArrayList<>();
            List<String> pending = new ArrayList<>();
            Map<String, Integer> settles = new HashMap<>();
            Map<String, Integer> resolves = new HashMap<>();

            for (int step = 0; step < 50; step++) {
                int op = rnd.nextInt(10);
                String id = "r" + step;
                if (op <= 3) {
                    int credits = 1 + rnd.nextInt(60);
                    long micro = rnd.nextBoolean() ? 0 : 1000L * rnd.nextInt(400);
                    if (k.reserve(id, "m", "model call", credits, micro) == Credits.Result.OK) open.add(id);
                } else if (op <= 5) {
                    if (!open.isEmpty()) {
                        String victim = open.remove(rnd.nextInt(open.size()));
                        k.settle(victim, 1 + rnd.nextInt(60), rnd.nextBoolean() ? 0L : 1000L * rnd.nextInt(300),
                                "provider");
                        settles.merge(victim, 1, Integer::sum);
                    }
                } else if (op == 6) {
                    if (!open.isEmpty()) {
                        String victim = open.remove(rnd.nextInt(open.size()));
                        k.settleUnknown(victim, "no usage");
                        pending.add(victim);
                        settles.merge(victim, 1, Integer::sum);
                    }
                } else if (op == 7) {
                    if (!pending.isEmpty()) {
                        String victim = pending.remove(rnd.nextInt(pending.size()));
                        k.resolve(victim, rnd.nextInt(50), rnd.nextBoolean() ? 0L : 1000L * rnd.nextInt(200),
                                "provider");
                        resolves.merge(victim, 1, Integer::sum);
                    }
                } else if (op == 8) {
                    if (!open.isEmpty()) {
                        String victim = open.remove(rnd.nextInt(open.size()));
                        k.refund(victim, "nothing ran");
                    }
                } else {
                    // Time moves: a few minutes, or across a midnight, or across a month.
                    int kind = rnd.nextInt(3);
                    if (kind == 0) c.now += (1 + rnd.nextInt(30)) * 60_000L;
                    else if (kind == 1) c.now += (12 + rnd.nextInt(24)) * 60L * 60_000L;
                    else c.now += (24L * 60L * 60L * 1000L) * (20 + rnd.nextInt(20));
                    k.leftToday();
                }

                // After every step: the replay must be the live state.
                Credits.State live = k.state();
                Credits.State rep = Credits.replay(b.lines);
                check("seed " + seed + " step " + step + ": day", eq(live.dayKey, rep.dayKey),
                        live.dayKey + " vs " + rep.dayKey);
                check("seed " + seed + " step " + step + ": spend", live.spentToday == rep.spentToday,
                        live.spentToday + " vs " + rep.spentToday);
                check("seed " + seed + " step " + step + ": hold", live.reservedToday == rep.reservedToday,
                        live.reservedToday + " vs " + rep.reservedToday);

                check("seed " + seed + " step " + step + ": paid", live.paidMicroUsd == rep.paidMicroUsd,
                        live.paidMicroUsd + " vs " + rep.paidMicroUsd);
                check("seed " + seed + " step " + step + ": paid hold",
                        live.paidReservedMicroUsd == rep.paidReservedMicroUsd,
                        live.paidReservedMicroUsd + " vs " + rep.paidReservedMicroUsd);
                check("seed " + seed + " step " + step + ": open",
                        live.held.size() == rep.held.size(), live.held.size() + " vs " + rep.held.size());
                check("seed " + seed + " step " + step + ": pending",
                        live.pending.size() == rep.pending.size(), live.pending.size() + " vs " + rep.pending.size());

                // Every seventh step, the process dies and comes back from the ledger alone.
                if (step % 7 == 6) {
                    k = new Credits(Credits.replay(b.lines), c, b);
                    open.clear();
                    for (String enc : k.state().held) open.add(enc.substring(0, enc.indexOf('|')));
                    pending.clear();
                    for (String enc : k.state().pending) pending.add(enc.substring(0, enc.indexOf('|')));
                }
            }

            // No request was charged twice, and no refunded request was charged at all.
            int doubles = 0;
            int afterRefund = 0;
            java.util.Set<String> refunded = new java.util.HashSet<>();
            for (String line : b.lines) {
                if (line.contains("\"kind\":\"refund\"")) {
                    String id = Credits.field(line, "id");
                    if (id != null) refunded.add(id);
                }
                if (line.contains("\"kind\":\"settle\"")) {
                    String id = Credits.field(line, "id");
                    if (id != null && settles.containsKey(id)) {
                        int n = settles.get(id);
                        if (n > 1) doubles++;
                        settles.put(id, 1);
                    }
                }
                if (line.contains("\"kind\":\"resolve\"")) {
                    String id = Credits.field(line, "id");
                    if (id != null) {
                        int n = resolves.getOrDefault(id, 0);
                        if (n > 1) doubles++;
                        resolves.put(id, 1);
                    }
                }
            }
            for (String id : refunded) {
                for (String line : b.lines) {
                    if (line.contains("\"kind\":\"settle\"") && line.contains("\"" + id + "\"")) afterRefund++;
                }
            }
            check("seed " + seed + ": no request was charged twice", doubles == 0, "doubles " + doubles);
            check("seed " + seed + ": no refunded request was charged", afterRefund == 0, "charged " + afterRefund);
            check("seed " + seed + ": the ledger ends where the balance is",
                    k.state().spentToday == Credits.replay(b.lines).spentToday,
                    k.state().spentToday + " vs " + Credits.replay(b.lines).spentToday);
        }
        System.out.println(steps + " checks");
        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
