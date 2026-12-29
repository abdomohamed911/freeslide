/** The guard that keeps one voice session from being started twice. */
public class OnceTest {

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

    public static void main(String[] args) throws Exception {
        System.out.println("-- OnceTest");

        final Object o = Class.forName("com.freeslide.Once").getDeclaredConstructor().newInstance();
        java.lang.reflect.Method begin = o.getClass().getDeclaredMethod("begin");
        java.lang.reflect.Method end = o.getClass().getDeclaredMethod("end");
        java.lang.reflect.Method running = o.getClass().getDeclaredMethod("running");
        java.lang.reflect.Method refused = o.getClass().getDeclaredMethod("refused");
        begin.setAccessible(true);
        end.setAccessible(true);
        running.setAccessible(true);
        refused.setAccessible(true);

        check("the first start is allowed", (Boolean) begin.invoke(o));
        check("a second start while one is in flight is turned away", !((Boolean) begin.invoke(o)));
        check("and the refusal is counted", (Integer) refused.invoke(o) == 1);
        check("a third one too", !((Boolean) begin.invoke(o)));
        check("both refusals counted", (Integer) refused.invoke(o) == 2);
        check("it still reads as running", (Boolean) running.invoke(o));

        end.invoke(o);
        check("after the end it is not running", !((Boolean) running.invoke(o)));
        check("and a start is allowed again", (Boolean) begin.invoke(o));
        end.invoke(o);

        // The real shape of the bug: two threads entering together. Exactly one must win.
        final Object g = Class.forName("com.freeslide.Once").getDeclaredConstructor().newInstance();
        final java.lang.reflect.Method b2 = g.getClass().getDeclaredMethod("begin");
        b2.setAccessible(true);
        final java.util.concurrent.atomic.AtomicInteger wins = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        Thread[] ts = new Thread[8];
        for (int i = 0; i < ts.length; i++) {
            ts[i] = new Thread(() -> {
                try {
                    go.await();
                } catch (InterruptedException ignored) {
                }
                try {
                    if ((Boolean) b2.invoke(g)) wins.incrementAndGet();
                } catch (Throwable ignored) {
                }
            });
            ts[i].start();
        }
        go.countDown();
        for (Thread t : ts) t.join();
        check("eight threads starting at once, exactly one gets in (got " + wins.get() + ")", wins.get() == 1);

        System.out.println();
        if (failed > 0) {
            System.out.println("OnceTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("OnceTest: " + passed + " passed, 0 failed");
    }
}
