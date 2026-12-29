package com.freeslide;

/**
 * A counter that says when the owner has changed the plan.
 *
 * A reply from the model arrives as a stream of commands, and the app runs them one after another. If the
 * owner types a new instruction in the middle of that, the commands still arriving belong to the plan he
 * just replaced. Each step remembers the count when it started; when the count moves, the rest of that
 * reply is dropped instead of run, so nothing from the old plan happens after the new one.
 *
 * Plain Java, so the rule is tested without a phone.
 */
public final class Epoch {

    private static final java.util.concurrent.atomic.AtomicLong NOW =
            new java.util.concurrent.atomic.AtomicLong(1);

    private Epoch() {
    }

    /** The current count. */
    public static long now() {
        return NOW.get();
    }

    /** The owner said something new: everything built before this moment is out of date. */
    public static long bump() {
        return NOW.incrementAndGet();
    }

    /** True when work started at {@code startedAt} belongs to a plan that has been replaced. */
    public static boolean stale(long startedAt) {
        return startedAt != NOW.get();
    }

    /** Only for tests: put the counter back where it started. */
    public static void resetForTest() {
        NOW.set(1);
    }
}
