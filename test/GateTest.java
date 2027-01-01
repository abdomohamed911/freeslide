import com.freeslide.Gate;
import com.freeslide.Windows;

/**
 * The gate a run meets on its first step, tested as the app runs it.
 *
 * The phone failure of 30 Dec: the goal was typed on FreeSlide's own screen, every observation was
 * com.freeslide with no elements, and every command, including open and home, was refused, so the run
 * could not leave the screen it started on. These are the cases that decide whether it can.
 */
public class GateTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    static Windows.Where other(String pkg) {
        return new Windows.Where(Windows.Kind.OTHER, pkg);
    }

    static Windows.Where own() {
        return new Windows.Where(Windows.Kind.OWN, "");
    }

    static Windows.Where unknown() {
        return new Windows.Where(Windows.Kind.UNKNOWN, "");
    }

    public static void main(String[] a) {
        String ownPkg = "com.freeslide";

        // From this app's own screen the two commands that leave it are allowed, and nothing else is.
        ok(Gate.foreground("open", "com.android.chrome", own(), ownPkg) == null, "own screen: open is allowed");
        ok(Gate.foreground("key", "home", own(), ownPkg) == null, "own screen: home is allowed");
        ok(Gate.foreground("home", "", own(), ownPkg) == null, "own screen: home by name is allowed");
        // Back and Recents are the phone's own navigation and are legal from any screen, including ours.
        ok(Gate.foreground("key", "back", own(), ownPkg) == null, "own screen: back is allowed");
        ok(Gate.foreground("back", "", own(), ownPkg) == null, "own screen: back by name is allowed");
        ok(Gate.foreground("key", "recents", own(), ownPkg) == null, "own screen: recents is allowed");
        ok(Gate.foreground("recents", "", own(), ownPkg) == null, "own screen: recents by name is allowed");
        ok(Gate.foreground("tap", "120 300", own(), ownPkg) != null, "own screen: a tap is refused");
        ok(Gate.foreground("press", "3", own(), ownPkg) != null, "own screen: a press is refused");
        ok(Gate.foreground("type", "hello", own(), ownPkg) != null, "own screen: typing is refused");
        ok(Gate.foreground("enter", "", own(), ownPkg) != null, "own screen: enter is refused");
        ok(Gate.foreground("swipe", "0 0 0 500", own(), ownPkg) != null, "own screen: a swipe is refused");
        ok(Gate.foreground("tap", "120 300", own(), ownPkg).startsWith("hard:"), "the refusal is hard");

        // An unknown screen behaves the same way: leave only.
        ok(Gate.foreground("open", "com.android.chrome", unknown(), ownPkg) == null, "unknown screen: open is allowed");
        ok(Gate.foreground("key", "home", unknown(), ownPkg) == null, "unknown screen: home is allowed");
        ok(Gate.foreground("tap", "120 300", unknown(), ownPkg) != null, "unknown screen: a tap is refused");
        ok(Gate.foreground("type", "hello", unknown(), ownPkg) != null, "unknown screen: typing is refused");
        ok(Gate.foreground("press", "1", unknown(), ownPkg) != null, "unknown screen: a press is refused");

        // Another app is the only place anything may be done, and even there the rest of the gate runs.
        ok(Gate.foreground("tap", "120 300", other("com.android.chrome"), ownPkg) == null, "another app: a tap passes the foreground rule");
        ok(Gate.foreground("type", "hello", other("com.android.chrome"), ownPkg) == null, "another app: typing passes the foreground rule");

        // A locked screen refuses everything, including the two escapes.
        ok(Gate.foreground("open", "com.android.chrome", own(), ownPkg, true) != null, "locked: open is refused");
        ok(Gate.foreground("key", "home", own(), ownPkg, true) != null, "locked: home is refused");
        ok(Gate.foreground("tap", "120 300", other("com.android.chrome"), ownPkg, true) != null, "locked: a tap is refused");
        ok(Gate.foreground("open", "com.android.chrome", other("com.android.chrome"), ownPkg, true) != null,
                "locked: open is refused even from another app");

        // After an escape, the app has to be confirmed before anything else happens.
        ok(Gate.stillNotThere("open com.android.chrome", other("com.android.chrome")) == null, "the open is confirmed");
        ok(Gate.stillNotThere("open com.android.chrome", unknown()) != null, "still unknown after open is a stop");
        ok(Gate.stillNotThere("key home", own()) != null, "still on our own screen after home is a stop");

        // No picture of this app's own screen, and none of a screen the phone will not name.
        ok(!Gate.maySendScreen(Windows.Kind.OWN), "our own screen is never sent");
        ok(!Gate.maySendScreen(Windows.Kind.UNKNOWN), "an unknown screen is never sent");
        ok(Gate.maySendScreen(Windows.Kind.OTHER), "another app's screen may be sent");

        // Stopping says what happened.
        ok(Gate.noAppReason(Windows.Kind.UNKNOWN).contains("unknown"), "the unknown reason names it");
        ok(Gate.noAppReason(Windows.Kind.OWN).contains("stayed in front"), "the own-screen reason names it");
        ok(!Gate.noAppReason(Windows.Kind.OWN).contains("no progress"), "a dead end is not called no progress");

        // The whole sequence his phone needed: own screen, open, confirmed, then act.
        Windows.Where now = own();
        ok(Gate.foreground("open", "com.android.chrome", now, ownPkg) == null, "step 1: open from our own screen");
        now = other("com.android.chrome");
        ok(Gate.stillNotThere("open com.android.chrome", now) == null, "step 2: the app is confirmed");
        ok(Gate.foreground("tap", "540 1200", now, ownPkg) == null, "step 3: a tap is allowed");


        // A window the phone names but cannot place is a wait, not a failure: the app that was just
        // opened may not have a window yet, and the open itself did work. This is the line that made a
        // working "open com.android.settings" log FAILED on 31 Dec.
        ok(Gate.stillNotThere("open com.android.settings", unknown()).startsWith("soft:"),
                "a named but unplaced front is a wait, not a failure");
        ok(Gate.stillNotThere("open com.android.settings", null).startsWith("soft:"),
                "no window at all is a wait");
        ok(Gate.stillNotThere("open com.android.settings", own()).startsWith("hard:"),
                "still on our own screen is a hard stop");

        System.out.println("GateTest ok: " + checks + " checks");
    }
}
