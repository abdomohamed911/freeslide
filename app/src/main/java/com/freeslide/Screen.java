package com.freeslide;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorSpace;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The hands. One accessibility service that reads the active window as a numbered list of
 * elements and acts on them by number, so the model never has to guess a coordinate.
 */
public class Screen extends AccessibilityService {

    public static volatile Screen I;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    /** The last thumbnail and its difference, so the app can tell a moving screen from a still one. */
    private static volatile byte[] lastThumb = null;
    private static volatile int lastDiffPct = -1;

    /** How much the picture moved since the last capture, 0 to 100, or -1 when there is nothing to compare. */
    public static int lastPixelDiffPct() {
        return lastDiffPct;
    }

    /** Nodes of the newest dump; element #N is nodes.get(N-1). */
    private final List<AccessibilityNodeInfo> nodes = new ArrayList<>();
    /** Which pane each of those nodes was in, so its line can be rebuilt after the order changes. */
    private final List<String> nodePanes = new ArrayList<>();
    /** Which reading of the screen the element numbers in nodes belong to. */
    private final Generation readings = new Generation();
    private final List<String> labels = new ArrayList<>();

    private static final int MAX_ELEMENTS = 160;
    private static final int MAX_CHARS = 7000;
    // Clock's timer screen puts the 1m/5m/10m/15m chips and Start below twelve levels of containers, so the
    // chips were never numbered and the model tapped coordinates it read off the picture: luck, not a
    // mechanism. Eighteen levels reaches them and the element cap still bounds the list.
    // 18 was too shallow for a real screen: a messaging app's first-run flow reported "44 elements, deeper than 18
    // levels", and the Send control the task needed was not in the list at all. 28 reaches the controls a person can
    // see, and the character budget still bounds the list.
    private static final int MAX_DEPTH = 28;

    @Override
    public void onCreate() {
        try {
            super.onCreate();
            Crash.install(this);
        } catch (Throwable t) {
            Journal.line("onCreate threw: " + Crash.firstLine(t));
        }
    }

    private static volatile long lastCallbackErrorAt = 0;

    /**
     * A callback that throws is what Android reports as a malfunctioning service. Every callback
     * goes through here: one line in the app's own log naming the callback, and at most one crash
     * file a minute, so a repeating fault cannot fill the disk.
     */
    private void callbackThrew(String where, Throwable t) {
        try {
            Journal.line(where + " threw: " + Crash.firstLine(t));
            long now = System.currentTimeMillis();
            if (now - lastCallbackErrorAt > 60000) {
                lastCallbackErrorAt = now;
                Crash.recordAsync(this, t);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onServiceConnected() {
        try {
            super.onServiceConnected();
            I = this;
            applyInfo();
            // Kept on disk, not only in the journal: a restart that takes screen control away is only visible after
            // the fact if the last time it was on survives the restart.
            Prefs.setScreenOnAt(System.currentTimeMillis());
            Journal.line("screen control on");
        } catch (Throwable t) {
            // Never let this throw: Android marks a service that throws here as malfunctioning and
            // will not hand it over again until the owner toggles it off and on.
            I = this;
            Crash.recordAsync(this, t);
            Journal.line("screen control started with an error: " + Crash.firstLine(t));
        }
    }

    private static final int WANT_FLAGS = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;

    /**
     * Ask for the flags the app needs, once. setServiceInfo is not free: on some builds it makes
     * the system replace the connection, and this runs from onServiceConnected, so a call that
     * changes nothing can put the service on a loop of being torn down and rebuilt every few
     * seconds. The flags are already there on a rebind, so this then does nothing at all.
     */
    private void applyInfo() {
        try {
            AccessibilityServiceInfo info = getServiceInfo();
            if (info == null) return;
            if ((info.flags & WANT_FLAGS) == WANT_FLAGS) return;
            info.flags |= WANT_FLAGS;
            setServiceInfo(info);
            Journal.line("screen control info updated");
        } catch (Throwable ignored) {
        }
    }

    private static volatile String lastPkg = "";
    private static volatile long lastPkgAt = 0;
    /** When the phone last said anything changed on screen: the clock settle detection reads. */
    private static volatile long lastEventAt = 0;

    /** How many accessibility events have arrived, so a run can tell whether the screen is busy without it. */
    private static final java.util.concurrent.atomic.AtomicInteger EVENTS =
            new java.util.concurrent.atomic.AtomicInteger();

    public static int eventCount() {
        return EVENTS.get();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // This runs on the main thread for every change on the phone, so it does nothing but note
        // the clock and the app in front. Anything slower belongs on the worker, never here.
        try {
            if (event == null) return;
            lastEventAt = System.currentTimeMillis();
            EVENTS.incrementAndGet();
            int type = event.getEventType();
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    || type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
                CharSequence p = event.getPackageName();
                if (p != null && p.length() > 0) {
                    lastPkg = p.toString();
                    lastPkgAt = System.currentTimeMillis();
                }
                // Both event types, because a dialog that owns no application window can arrive only as a
                // windows-changed: the background-run prompt did not appear as a state change at all.
                noteWindow(event);
                // And the same stream says when it has gone. A recorded dialog was never cleared once it was
                // answered, so the run parked on it until its ceiling while the owner had already pressed Allow:
                // "the run is waiting, not stopping" repeated for three minutes with no window in front.
                if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
                    try {
                        if (systemWindow() == null && !seenPkg.isEmpty()) clearSystemDialog();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            callbackThrew("onAccessibilityEvent", t);
        }
    }

    /** The last window that appeared and was not ours: the dialog a run has to stop for. */
    private static volatile String seenPkg = "";
    private static volatile String seenTitle = "";
    private static volatile String seenButtons = "";
    private static volatile String seenClass = "";
    private static volatile long seenAt = 0;
    /** The last window triple written to the journal, so the same dialog is not written on every event. */
    private static volatile String seenLogged = "";
    /** The newest window line, kept across a run's journal clear so the round can still read it. */
    private static volatile String lastWindowLine = "";
    private static volatile int windowsLogged = 0;

    /** The newest window the event stream carried, as package|class|title|buttons, or "" when none was recorded. */
    public static String lastWindowLine() {
        return lastWindowLine;
    }

    /** How long ago the newest window line arrived, so a stale one cannot be mistaken for the screen in front. */
    public static long lastWindowAgeMs() {
        return seenAt <= 0 ? Long.MAX_VALUE : System.currentTimeMillis() - seenAt;
    }

    /** The newest window that reads as a dialog, which is the one worth carrying into a run. */
    private static volatile String lastDialogLine = "";

    public static String lastDialogLine() {
        return lastDialogLine;
    }

    /**
     * A window appeared. If it is not ours, remember what it says.
     *
     * The active window is event-driven: it is whichever window fired the last state-change event. A dialog that
     * appears is exactly that, so this is where it is seen first, before the run loop next reads the screen. The tree
     * is read from the event's own source, which is that window's, and only the title and the button labels are kept:
     * enough to say in plain words what the phone is asking, in the language it is asking in.
     */
    private void noteWindow(AccessibilityEvent event) {
        try {
            CharSequence p = event.getPackageName();
            String pkg = p == null ? "" : p.toString();
            // Not "pkg.isEmpty(): return". A system dialog that belongs to no app reports no package, and dropping
            // those is why the "Let app always run in background?" prompt never reached the record while the soft
            // keyboard did. Only our own windows are skipped, and one of them coming to the front is the clearest
            // sign that the dialog is answered: the app is in front again.
            if (Front.own(pkg, ownPackage())) {
                clearSystemDialog();
                return;
            }
            // A record with nothing in it is not a window: it was stored as the newest dialog-shaped one and then
            // read back as a live decision request, which parked every run at step 0 with no dialog on the screen.
            if (pkg.isEmpty() && seenClass.isEmpty()) return;
            // The package alone is worth recording: a dialog that cannot be read is still a dialog, and the run
            // has to be able to say it is waiting on one.
            seenPkg = pkg;
            seenAt = System.currentTimeMillis();
            CharSequence cls = event.getClassName();
            seenClass = cls == null ? "" : cls.toString();
            // The event's own words, which arrive even when its source does not. A system dialog that belongs to
            // another app has no source to read in most cases, and the window walk returns nothing at all while it
            // owns the screen, so this list is the only place its title and buttons exist.
            StringBuilder fromEvent = new StringBuilder();
            try {
                java.util.List<CharSequence> texts = event.getText();
                if (texts != null) {
                    for (CharSequence t : texts) {
                        if (t == null || t.toString().trim().isEmpty()) continue;
                        if (fromEvent.length() < 200) fromEvent.append(fromEvent.length() == 0 ? "" : " ").append(t.toString().trim());
                    }
                }
                CharSequence desc = event.getContentDescription();
                if (fromEvent.length() == 0 && desc != null && !desc.toString().trim().isEmpty()) {
                    fromEvent.append(desc.toString().trim());
                }
            } catch (Throwable ignored) {
            }
            AccessibilityNodeInfo src = event.getSource();
            StringBuilder title = new StringBuilder();
            StringBuilder buttons = new StringBuilder();
            if (src != null) {
                collect(src, title, buttons, 0);
            }
            if (title.length() == 0 && fromEvent.length() > 0) title.append(fromEvent);
            seenPkg = pkg;
            seenTitle = title.toString().trim();
            seenButtons = buttons.toString().trim();
            seenAt = System.currentTimeMillis();
            // What the event actually carried, once per distinct window, and only when it reads as a dialog. A round
            // that still sees nothing named can then tell "the event never arrived" from "it arrived and said
            // nothing", which is the difference between a listener problem and a wording problem.
            // Every distinct window that is not ours, once, exactly as the event carried it. Not only the ones that
            // read as a dialog: a dialog that appears before a run starts is written and then wiped by the run's own
            // Journal.clear(), and gating this line on a classification meant the round could not tell "no event"
            // from "event wiped". Capped, so a session cannot flood the log with app switches.
            String triple = seenPkg + "|" + seenClass + "|" + seenTitle + "|" + seenButtons;
            if (!triple.equals(seenLogged) && windowsLogged < 40) {
                seenLogged = triple;
                windowsLogged++;
                lastWindowLine = triple;
                if (!Permission.fromWindow(seenPkg, seenClass, seenTitle, seenButtons).isEmpty()) lastDialogLine = triple;
                Journal.line("window: " + triple);
            }
        } catch (Throwable t) {
            callbackThrew("noteWindow", t);
        }
    }

    private void collect(AccessibilityNodeInfo n, StringBuilder title, StringBuilder buttons, int depth) {
        if (n == null || depth > 12) return;
        try {
            CharSequence t = n.getText();
            CharSequence d = n.getContentDescription();
            CharSequence cls = n.getClassName();
            String text = t != null ? t.toString() : (d != null ? d.toString() : "");
            boolean button = cls != null && cls.toString().toLowerCase(java.util.Locale.ROOT).contains("button");
            if (!text.trim().isEmpty()) {
                if (button) {
                    if (buttons.length() < 200) buttons.append(buttons.length() == 0 ? "" : " / ").append(text.trim());
                } else if (title.length() < 200) {
                    title.append(title.length() == 0 ? "" : " ").append(text.trim());
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), title, buttons, depth + 1);
        } catch (Throwable ignored) {
        }
    }

    /**
     * The system window that is on screen now, found by enumerating the windows rather than by waiting for an event.
     *
     * Two dialogs went unnamed in one round, so the event is not the only route to take: getWindows() returns the
     * windows Android reports, each with a type, and a dialog is a TYPE_SYSTEM window that is not ours. This reads it
     * where it is, whatever events did or did not arrive.
     */
    public String[] systemWindow() {
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                if (w == null || w.getType() != AccessibilityWindowInfo.TYPE_SYSTEM) continue;
                // The status bar, the navigation bar, the shade and the quick settings panel are TYPE_SYSTEM too.
                // Treating them as a dialog parked every run on a decision nobody was being asked for: with no dialog
                // on the screen at all, a run waited for three minutes and was stopped by hand.
                String where = "";
                try {
                    CharSequence t = w.getTitle();
                    where = t == null ? "" : t.toString().toLowerCase(java.util.Locale.ROOT);
                } catch (Throwable ignored) {
                }
                if (where.contains("status bar") || where.contains("navigation bar")
                        || where.contains("notification shade") || where.contains("quick settings")
                        || where.contains("recents")) {
                    continue;
                }
                AccessibilityNodeInfo root = null;
                try {
                    root = w.getRoot();
                } catch (Throwable ignored) {
                }
                if (root == null) continue;
                CharSequence p = root.getPackageName();
                String pkg = p == null ? "" : p.toString();
                if (pkg.isEmpty() || Front.own(pkg, ownPackage())) continue;
                // And the window's own class has to say dialog. A system window that is not a dialog is the phone's
                // furniture, not a question, and it is never something to wait on.
                CharSequence rc = null;
                try {
                    rc = root.getClassName();
                } catch (Throwable ignored) {
                }
                String cls = rc == null ? "" : rc.toString();
                if (!cls.toLowerCase(java.util.Locale.ROOT).contains("dialog")) continue;
                StringBuilder title = new StringBuilder();
                StringBuilder buttons = new StringBuilder();
                collect(root, title, buttons, 0);
                if (title.length() == 0 && buttons.length() == 0) continue;
                return new String[]{pkg, title.toString().trim(), buttons.toString().trim(), cls};
            }
        } catch (Throwable t) {
            callbackThrew("systemWindow", t);
        }
        return null;
    }

    /** The dialog that appeared and is not ours, as package, title and buttons, or null when there is none. */
    public String[] systemDialog() {
        long at = seenAt;
        if (at == 0 || System.currentTimeMillis() - at > 120000) return null;
        String pkg = seenPkg == null ? "" : seenPkg;
        if (!pkg.isEmpty() && Front.own(pkg, ownPackage())) return null;
        if (pkg.isEmpty() && Permission.fromWindow(pkg, seenClass, seenTitle, seenButtons).isEmpty()) return null;
        return new String[]{pkg, seenTitle, seenButtons, seenClass};
    }

    /** Forget the dialog once it has been answered or has gone. */
    public void clearSystemDialog() {
        seenAt = 0;
        seenPkg = "";
        seenTitle = "";
        seenButtons = "";
        seenClass = "";
        seenLogged = "";
        lastDialogLine = "";
    }

    /** The app in front, from the newest window event, falling back to the window root. */
    /**
     * The app in front, from the windows rather than from the last event.
     *
     * Every window event used to set the last package, including our own overlay's, so the app could
     * report its own screen while the screen was Chrome. The windows say which app is really in front;
     * when none does, the answer is empty, which means observe again rather than act on a guess.
     */
    /** True while the lock screen is up: nothing is opened or pressed then, not even home. */
    public boolean locked() {
        try {
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) getSystemService(android.content.Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable t) {
            Journal.line("locked: could not be read (" + Crash.firstLine(t) + "), so it is treated as locked");
            return true;
        }
    }

    /** The three states, for the gate: another app, this app, or one that cannot be told. */
    public Windows.Where where() {
        java.util.List<Windows.Win> list = new java.util.ArrayList<>();
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                if (w == null) continue;
                AccessibilityNodeInfo root = null;
                try {
                    root = w.getRoot();
                } catch (Throwable ignored) {
                }
                CharSequence p = root == null ? null : root.getPackageName();
                list.add(new Windows.Win(w.getType(), w.isActive(), w.isFocused(),
                        p == null ? "" : p.toString()));
            }
        } catch (Throwable ignored) {
        }
        return Windows.where(list, ownPackage());
    }

    /**
     * True when this app's own screen has read as the one in front twice, 150 ms apart.
     *
     * One reading is not enough to move the owner's phone: a transition can report this app for a moment after
     * another one is opened, and acting on that would send him to the launcher mid-task.
     */
    public boolean ownScreenStable() {
        Windows.Where first = where();
        if (first == null || first.kind != Windows.Kind.OWN) return false;
        Screen.sleep(150);
        Windows.Where second = where();
        return second != null && second.kind == Windows.Kind.OWN;
    }

    /**
     * True when the screen in front has read the same way twice, 150 ms apart, and that way is one nothing may be
     * pressed on: our own screen, or one the phone will not name. A resumed run sat on "no application window answered
     * yet" for four minutes and was refused on every step; the same way out applies to both.
     */
    public boolean unpressableStable() {
        Windows.Where first = where();
        if (first == null) return false;
        if (first.kind == Windows.Kind.OTHER) return false;
        Screen.sleep(150);
        Windows.Where second = where();
        return second != null && second.kind == first.kind;
    }

    /** Every window the phone shows, with the package behind it when one answers. */
    private void collectWindows(java.util.List<Windows.Win> list) {
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                if (w == null) continue;
                AccessibilityNodeInfo root = null;
                try {
                    root = w.getRoot();
                } catch (Throwable ignored) {
                }
                CharSequence p = root == null ? null : root.getPackageName();
                list.add(new Windows.Win(w.getType(), w.isActive(), w.isFocused(),
                        p == null ? "" : p.toString()));
            }
        } catch (Throwable t) {
            Journal.line("foreground: the window list failed with " + Crash.firstLine(t));
        }
    }

    public String foreground() {
        String own = ownPackage();
        java.util.List<Windows.Win> list = new java.util.ArrayList<>();
        collectWindows(list);
        String picked = Windows.pick(list, own, lastPkg);
        if (picked.isEmpty()) {
            // An app that has just been opened may have no window yet. One short retry covers the gap,
            // and the line is written once a minute at most instead of on every call.
            try {
                Thread.sleep(120);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            list.clear();
            collectWindows(list);
            picked = Windows.pick(list, own, lastPkg);
            long now = System.currentTimeMillis();
            if (picked.isEmpty() && now - lastUnknownLog > 60000) {
                lastUnknownLog = now;
                Journal.line("foreground: no application window answered yet, so the app in front is unknown");
            }
        }
        return picked;
    }

    /**
     * True when this app's own window is in front, so a screenshot would be of itself.
     *
     * The run works on another app. Its own screen in front means the next thing it sees is itself, and the
     * next step it writes is "open the app that is already open".
     */
    public synchronized boolean ownInFront() {
        java.util.List<Windows.Win> list = new java.util.ArrayList<>();
        collectWindows(list);
        return Windows.ownInFront(list, ownPackage());
    }

    /** When the unknown-front line was last written, so it is not written on every call. */
    private long lastUnknownLog = 0;

    /** True for the parts of the phone that are not an app: the launcher, the shade, the keyboard. */
    public boolean isSystemSurface(String pkg) {
        if (pkg == null || pkg.isEmpty()) return true;
        if (pkg.equals(getPackageName())) return true;
        if (pkg.startsWith("com.android.systemui")) return true;
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && ri.activityInfo.packageName.equals(pkg)) return true;
        } catch (Throwable ignored) {
        }
        String p = pkg.toLowerCase();
        return p.contains("launcher") || p.contains("inputmethod") || p.contains(".home");
    }

    /** Waits for an app window to actually take the screen after it is started. */
    public boolean waitForPackage(String pkg, int ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            String f = foreground();
            if (f != null && f.startsWith(pkg)) return true;
            String root = frontPackage();
            if (root != null && root.startsWith(pkg)) return true;
            sleep(150);
        }
        return false;
    }

    @Override
    public void onInterrupt() {
        try {
            Journal.line("interrupted");
        } catch (Throwable t) {
            callbackThrew("onInterrupt", t);
        }
    }

    @Override
    public void onRebind(Intent intent) {
        try {
            Journal.line("screen control bound again");
        } catch (Throwable ignored) {
        }
        super.onRebind(intent);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        try {
            if (I == this) I = null;
            // The card goes with the service, so it is taken away here too, not only in onDestroy.
            Overlay.screenControlGone();
            // What the phone thinks of this process when the service is taken away tells apart the two
            // causes: the system dropping the client, or the process itself going down.
            String importance = "?";
            try {
                android.app.ActivityManager am = (android.app.ActivityManager)
                        getSystemService(android.content.Context.ACTIVITY_SERVICE);
                if (am != null) {
                    android.app.ActivityManager.RunningAppProcessInfo me = null;
                    for (android.app.ActivityManager.RunningAppProcessInfo pi : am.getRunningAppProcesses()) {
                        if (pi.processName.equals(getPackageName())) {
                            me = pi;
                            break;
                        }
                    }
                    importance = me == null ? "not listed" : ("importance " + me.importance);
                }
            } catch (Throwable ignored) {
            }
            Journal.line("screen control off (" + importance + ")");
            return super.onUnbind(intent);
        } catch (Throwable t) {
            callbackThrew("onUnbind", t);
            return false;
        }
    }

    @Override
    public void onDestroy() {
        try {
            // The system destroying the service is a different fault from it dropping the client, and
            // this line is what tells them apart in the log.
            Journal.line("screen control destroyed by the system");
            if (I == this) I = null;
            Overlay.screenControlGone();
            super.onDestroy();
        } catch (Throwable t) {
            callbackThrew("onDestroy", t);
        }
    }

    // ---------------------------------------------------------------- reading

    public String frontPackage() {
        try {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r == null) return "";
            CharSequence p = r.getPackageName();
            return p == null ? "" : p.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    public String screenSize() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        return dm.widthPixels + "x" + dm.heightPixels;
    }

    // ---------------------------------------------------------------- touching a node

    // A node is a handle on the phone's live tree, and the tree moves while it is read: between two
    // calls a node can be detached or recycled, and every call on it then throws
    // IllegalStateException. Every touch goes through one of these, so a dead node costs one element
    // instead of the whole read.

    private static Rect box(AccessibilityNodeInfo n) {
        if (n == null) return null;
        try {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            return r;
        } catch (Throwable t) {
            return null;
        }
    }

    private static CharSequence textOf(AccessibilityNodeInfo n) {
        try {
            return n == null ? null : n.getText();
        } catch (Throwable t) {
            return null;
        }
    }

    private static CharSequence descOf(AccessibilityNodeInfo n) {
        try {
            return n == null ? null : n.getContentDescription();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String packageOf(AccessibilityNodeInfo n) {
        try {
            CharSequence p = n.getPackageName();
            return p == null ? "" : p.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static CharSequence classOf(AccessibilityNodeInfo n) {
        try {
            return n == null ? null : n.getClassName();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String viewIdOf(AccessibilityNodeInfo n) {
        try {
            return n == null ? null : n.getViewIdResourceName();
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isClickable(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isClickable();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isLongClickable(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isLongClickable();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isEditable(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isEditable();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isPassword(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isPassword();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isCheckable(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isCheckable();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isChecked(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isChecked();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isScrollable(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isScrollable();
        } catch (Throwable t) {
            return false;
        }
    }

    /** True unless the tree says the node is disabled. Read defensively: a dead node answers nothing. */
    private static boolean enabled(AccessibilityNodeInfo n) {
        try {
            return n.isEnabled();
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean isFocused(AccessibilityNodeInfo n) {
        try {
            return n != null && n.isFocused();
        } catch (Throwable t) {
            return false;
        }
    }

    private static int childCount(AccessibilityNodeInfo n) {
        try {
            return n == null ? 0 : n.getChildCount();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static AccessibilityNodeInfo childOf(AccessibilityNodeInfo n, int i) {
        try {
            return n == null ? null : n.getChild(i);
        } catch (Throwable t) {
            return null;
        }
    }

    private static AccessibilityNodeInfo parentOf(AccessibilityNodeInfo n) {
        try {
            return n == null ? null : n.getParent();
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean action(AccessibilityNodeInfo n, int what) {
        try {
            return n != null && n.performAction(what);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean action(AccessibilityNodeInfo n, int what, Bundle args) {
        try {
            return n != null && n.performAction(what, args);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean worthShowing(AccessibilityNodeInfo n) {
        if (isClickable(n) || isEditable(n) || isLongClickable(n) || isCheckable(n) || isScrollable(n)) return true;
        CharSequence t = textOf(n);
        if (t != null && t.toString().trim().length() > 0) return true;
        CharSequence d = descOf(n);
        return d != null && d.toString().trim().length() > 0;
    }

    private static String clean(CharSequence cs, int max) {
        if (cs == null) return "";
        String s = cs.toString().replace('\n', ' ').replace('\r', ' ').trim();
        while (s.contains("  ")) s = s.replace("  ", " ");
        return s.length() > max ? s.substring(0, max) + "\u2026" : s;
    }

    private String render(AccessibilityNodeInfo n, int id) {
        Rect r = box(n);
        StringBuilder sb = new StringBuilder();
        sb.append('#').append(id).append(' ');
        CharSequence clsCs = classOf(n);
        String cls = clsCs == null ? "?" : clsCs.toString();
        int dot = cls.lastIndexOf('.');
        if (dot >= 0) cls = cls.substring(dot + 1);
        sb.append('[').append(cls).append(']');
        String text = clean(textOf(n), 80);
        String desc = clean(descOf(n), 50);
        String vid = viewIdOf(n);
        // A password field's contents are never put in the prompt, whatever the tree hands over. The
        // model is told the field is there and that it is a password; it is not told what is in it.
        if (isPassword(n)) {
            sb.append(" \"(a password field: its contents are not read)\"");
        } else if (!text.isEmpty()) {
            sb.append(" \"").append(text).append('"');
        }
        if (!desc.isEmpty() && !desc.equals(text)) sb.append(" desc=\"").append(desc).append('"');
        if (vid != null && !vid.isEmpty()) {
            int slash = vid.lastIndexOf('/');
            sb.append(" id=").append(slash >= 0 ? vid.substring(slash + 1) : vid);
        }
        sb.append(" @").append(r == null ? 0 : r.centerX()).append(',').append(r == null ? 0 : r.centerY());
        if (isClickable(n)) sb.append(" click");
        if (isEditable(n)) sb.append(" edit");
        if (isPassword(n)) sb.append(" password");
        if (isCheckable(n)) sb.append(isChecked(n) ? " on" : " off");
        if (isScrollable(n)) sb.append(" scroll");
        if (isFocused(n)) sb.append(" focused");
        // A disabled control is not a control: Clock's timer screen has three columns and only the active one is
        // enabled, which is the only way the run can tell where the digits will land. Without it the run pressed
        // 7, 0, 0 and got 77 minutes.
        if (!enabled(n)) sb.append(" disabled");
        return sb.toString();
    }

    /** Re-reads the screen and numbers its elements. Element ids are valid until the next dump. */
    /** Which read of the screen this is. An element number only means anything within one of these. */
    private int readSeq = 0;

    /** The number of the most recent read, for callers that hand element numbers around. */
    public synchronized int readId() {
        return readSeq;
    }

    /** The last reading as one object, or null before the first read. */
    private volatile Observation lastObs;

    /**
     * Let go of everything a reading holds. Called when a run ends, so the nodes, the cached reading and
     * any touch still in flight are not left behind holding the phone's accessibility state.
     */
    public synchronized void release() {
        Gestures.invalidateAll();
        for (AccessibilityNodeInfo n : nodes) {
            try {
                if (n != null) n.recycle();
            } catch (Throwable ignored) {
            }
        }
        nodes.clear();
    }

    public Observation observation() {
        return lastObs;
    }

    /**
     * Read the screen. Every read is one observation: it gets an id, a time, the screen geometry and the
     * app in front, and that line goes at the top of what the model sees, so a picture and a list can be
     * told apart from a newer one.
     */
    public synchronized String dump() {
        long startedAt = android.os.SystemClock.uptimeMillis();
        String body = readScreen();
        Observation obs = record(startedAt, body);
        if (obs == null) return body;
        return obs.line(android.os.SystemClock.uptimeMillis()) + "\n" + body;
    }

    /**
     * The current reading, reusing the last one when nothing has happened on screen since.
     *
     * Android reports every change to the accessibility tree. If no event has arrived since the last
     * reading, the screen is the same screen, and reading it again would cost a walk of the tree, a new
     * element numbering and a fresh prompt, all to say the same thing. It also broke element numbers:
     * a re-read that nothing asked for advanced the reading, so every press looked stale.
     */
    public synchronized Observation observe() {
        Observation last = lastObs;
        long now = System.currentTimeMillis();
        if (last != null && Observe.reuse(lastReadWallMs, lastEventAt, now)) {
            Journal.line("screen observation #" + last.id + " reused: nothing has changed since it was taken");
            return last;
        }
        dump();
        Observation fresh = lastObs;
        return fresh == null ? last : fresh;
    }

    /** When the last reading was taken, wall clock, for the reuse rule. */
    private volatile long lastReadWallMs = 0;

    /** Take the observation for the reading that just happened. */
    private Observation record(long startedAt, String body) {
        try {
            int rot = 0;
            try {
                Display d = getDisplay();
                if (d != null) rot = d.getRotation() * 90;
            } catch (Throwable ignored) {
            }
            int w = 0, h = 0;
            try {
                android.util.DisplayMetrics m = getResources().getDisplayMetrics();
                w = m.widthPixels;
                h = m.heightPixels;
            } catch (Throwable ignored) {
            }
            String pkg = "";
            try {
                pkg = frontPackage();
            } catch (Throwable ignored) {
            }
            // The time the read started, not the time it finished: that is how old the picture is by
            // the time the model sees it.
            java.util.List<String> list = new java.util.ArrayList<>(labels);
            Observation obs = new Observation(readings.current(), startedAt, rot, w, h, pkg, nodes.size(),
                    list, Observation.TREE, Observation.fingerprintOf(list), body == null ? "" : body,
                    elements());
            lastObs = obs;
            lastReadWallMs = System.currentTimeMillis();
            // The observation is written down once per reading, so a run can be checked for the id the
            // model was given instead of trusting that it was told one.
            Journal.line(obs.line(android.os.SystemClock.uptimeMillis()));
            return obs;
        } catch (Throwable t) {
            return null;
        }
    }

    /** The screen's height in pixels, for the top and bottom bands. */
    private int screenHeight() {
        try {
            return getResources().getDisplayMetrics().heightPixels;
        } catch (Throwable t) {
            return 0;
        }
    }

    private synchronized String readScreen() {
        readSeq++;
        nodes.clear();
        nodePanes.clear();
        readings.next();
        labels.clear();
        // Every window, not only the active one: the status bar, a dialog and the keyboard are windows of their
        // own, and reading one root left them invisible. This app's own overlay is skipped, and so is any window
        // of this app: a run must never act on its own screen.
        List<AccessibilityNodeInfo> roots = new ArrayList<>();
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> wins = getWindows();
            if (wins != null) {
                for (android.view.accessibility.AccessibilityWindowInfo w : wins) {
                    if (w == null) continue;
                    if (w.getType() == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue;
                    AccessibilityNodeInfo r = w.getRoot();
                    if (r == null) continue;
                    CharSequence pk = r.getPackageName();
                    if (pk != null && Front.own(pk.toString(), ownPackage())) continue;
                    roots.add(r);
                }
            }
        } catch (Throwable ignored) {
        }
        AccessibilityNodeInfo root;
        try {
            root = getRootInActiveWindow();
        } catch (Throwable t) {
            root = null;
        }
        if (roots.isEmpty() && root != null) roots.add(root);
        if (roots.isEmpty()) return "(nothing readable: this app may block screen access)";

        StringBuilder sb = new StringBuilder();
        Set<String> seen = new HashSet<>();
        List<Rect> panes = panes();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        ArrayDeque<Integer> depth = new ArrayDeque<>();
        for (AccessibilityNodeInfo r : roots) {
            queue.add(r);
            depth.add(0);
        }
        int chars = 0;
        boolean cutShort = false;
        boolean toldAboutADeadNode = false;
        while (!queue.isEmpty() && nodes.size() < MAX_ELEMENTS && chars < MAX_CHARS) {
            AccessibilityNodeInfo n = queue.poll();
            Integer dBox = depth.poll();
            int d = dBox == null ? 0 : dBox;
            if (n == null) continue;
            if (d > MAX_DEPTH) {
                cutShort = true;
                continue;
            }
            // One node that died between two calls must not end the read: each element is its own try.
            try {
                Rect b = box(n);
                if (b != null && worthShowing(n) && b.width() > 0 && b.height() > 0
                        && !Front.own(packageOf(n), ownPackage())) {
                    String pane = paneOf(b, panes);
                    String line = render(n, nodes.size() + 1) + (pane.isEmpty() ? "" : " in " + pane);
                    if (seen.add(line)) {
                        nodes.add(n);
                        labels.add(line);
                        nodePanes.add(pane);
                        sb.append(line).append('\n');
                        chars += line.length();
                    }
                }
            } catch (Throwable t) {
                if (!toldAboutADeadNode) {
                    toldAboutADeadNode = true;
                    Journal.line("an element died while the screen was read: " + Crash.firstLine(t));
                }
            }
            for (int i = 0; i < childCount(n); i++) {
                AccessibilityNodeInfo c = childOf(n, i);
                if (c != null) {
                    queue.add(c);
                    depth.add(d + 1);
                }
            }
        }
        boolean truncated = cutShort || nodes.size() >= MAX_ELEMENTS || chars >= MAX_CHARS;
        if (truncated) {
            // The top and bottom of the screen are where the controls live: YouTube's search icon, its tab strip
            // under the status bar, and its bottom navigation were the three things the owner could neither see
            // nor press. Whatever the caps did, those bands are read and kept.
            int h = screenHeight();
            int band = Math.max(1, h * 15 / 100);
            int added = 0;
            for (AccessibilityNodeInfo r : roots) {
                ArrayDeque<AccessibilityNodeInfo> q2 = new ArrayDeque<>();
                ArrayDeque<Integer> d2 = new ArrayDeque<>();
                q2.add(r);
                d2.add(0);
                while (!q2.isEmpty() && nodes.size() < MAX_ELEMENTS + 40) {
                    AccessibilityNodeInfo n = q2.poll();
                    Integer db = d2.poll();
                    int d = db == null ? 0 : db;
                    if (n == null || d > MAX_DEPTH + 2) continue;
                    try {
                        Rect b = box(n);
                        if (b != null && b.width() > 0 && b.height() > 0 && worthShowing(n)
                                && (b.top < band || b.bottom > h - band)
                                && !Front.own(packageOf(n), ownPackage())) {
                            String pane = paneOf(b, panes);
                            String line = render(n, nodes.size() + 1) + (pane.isEmpty() ? "" : " in " + pane);
                            if (seen.add(line)) {
                                nodes.add(n);
                                labels.add(line);
                                nodePanes.add(pane);
                                sb.append(line).append('\n');
                                added++;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    for (int i = 0; i < childCount(n); i++) {
                        AccessibilityNodeInfo c = childOf(n, i);
                        if (c != null) {
                            q2.add(c);
                            d2.add(d + 1);
                        }
                    }
                }
            }
            if (added > 0) {
                Journal.line("screen list: kept " + added + " control(s) from the top and bottom of the screen");
            }
        }
        if (truncated) {
            // A list that stopped early must say so. Without it the model reads the list as the whole screen
            // and taps coordinates it guessed off a screenshot, which is how the 5m chip was pressed.
            Journal.line("the screen list stopped early: " + nodes.size() + " elements, "
                    + (cutShort ? "deeper than " + MAX_DEPTH + " levels" : "at the element cap")
                    + ", so some controls are not in it");
            sb.append("(this list stopped before every control on the screen: there is more here than is listed."
                    + " Scroll, or look again, instead of tapping a point you worked out from the picture)\n");
        }
        if (nodes.isEmpty()) sb.append("(no labelled elements on this screen)\n");
        // Numbered in the order a person reads the screen, not the order the tree happened to hand the
        // elements over. Arabic rows run right to left, English rows left to right, rows top to bottom.
        if (nodes.size() > 1) {
            try {
                java.util.List<Order.Box> boxes = new ArrayList<>();
                java.util.IdentityHashMap<Order.Box, Integer> where = new java.util.IdentityHashMap<>();
                for (int i = 0; i < nodes.size(); i++) {
                    Rect b = box(nodes.get(i));
                    String t = labelOf(nodes.get(i));
                    Order.Box ob = new Order.Box(b == null ? 0 : b.left, b == null ? 0 : b.top,
                            b == null ? 0 : b.right, b == null ? 0 : b.bottom, t);
                    boxes.add(ob);
                    where.put(ob, i);
                }
                java.util.List<Order.Box> ordered = Order.reading(boxes);
                java.util.List<AccessibilityNodeInfo> n2 = new ArrayList<>();
                for (Order.Box ob : ordered) {
                    Integer at = where.get(ob);
                    if (at != null) n2.add(nodes.get(at));
                }
                if (n2.size() == nodes.size()) {
                    java.util.List<String> panes2 = new ArrayList<>();
                    for (Order.Box ob : ordered) {
                        Integer at = where.get(ob);
                        panes2.add(at == null ? "" : nodePanes.get(at));
                    }
                    nodes.clear();
                    nodes.addAll(n2);
                    nodePanes.clear();
                    nodePanes.addAll(panes2);
                    labels.clear();
                    sb.setLength(0);
                    for (int i = 0; i < nodes.size(); i++) {
                        String pane = nodePanes.get(i);
                        String line = render(nodes.get(i), i + 1) + (pane.isEmpty() ? "" : " in " + pane);
                        labels.add(line);
                        sb.append(line).append('\n');
                    }
                }
            } catch (Throwable t) {
                Journal.line("the screen order was left as it came: " + Crash.firstLine(t));
            }
        }
        return sb.toString();
    }

    /** The words an element carries, for deciding which way a row reads. */
    private String labelOf(AccessibilityNodeInfo n) {
        try {
            CharSequence t = textOf(n);
            if (t != null && t.length() > 0) return t.toString();
            CharSequence d = descOf(n);
            return d == null ? "" : d.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** This app's own package, so a run never presses its own chat. */
    public String ownPackage() {
        try {
            return getPackageName();
        } catch (Throwable t) {
            return "com.freeslide";
        }
    }

    /** The reading the current element numbers belong to. */
    public long reading() {
        return readings.current();
    }

    /**
     * The fingerprint of the element list in hand, without reading the tree again. A command is checked
     * against this: the list it was built from is either still the list on the phone or it is not.
     */
    public String currentFingerprint() {
        Observation o = lastObs;
        if (o != null) return o.fingerprint;
        return Observation.fingerprintOf(labels);
    }

    /**
     * The words of the reading in hand, joined, for a check that has to read the screen rather than a control.
     *
     * The window event stream is one source of "what is in front" and it can miss a dialog raised inside another app;
     * the element list in hand is the other, and a delete confirmation's own title and buttons are in it.
     */
    public String readingText() {
        StringBuilder sb = new StringBuilder();
        java.util.List<String> from = labels;
        if (from != null) {
            for (String line : from) {
                if (line != null && !line.isEmpty()) sb.append(line).append(' ');
            }
        }
        return sb.toString().trim();
    }

    /** How many of the elements in hand carry words, which is what decides whether a picture is needed. */
    public int labelled() {
        Observation o = lastObs;
        if (o != null) return o.labelled();
        int n = 0;
        for (String line : labels) if (line != null && line.indexOf('"') >= 0) n++;
        return n;
    }

    /** True when the numbers the caller was given are from an older reading of this screen. */
    public boolean readingIsStale(long given) {
        return readings.missing(given) || readings.stale(given);
    }

    public synchronized int elementCount() {
        return nodes.size();
    }

    /** The elements of the reading in hand, as fields rather than as rendered lines. */
    private java.util.List<Observation.Element> elements() {
        java.util.List<Observation.Element> out = new java.util.ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            try {
                AccessibilityNodeInfo n = nodes.get(i);
                if (n == null) continue;
                Rect r = box(n);
                java.util.List<String> acts = new java.util.ArrayList<>();
                if (isClickable(n)) acts.add("click");
                if (isLongClickable(n)) acts.add("long_click");
                if (isScrollable(n)) acts.add("scroll");
                if (isEditable(n)) acts.add("set_text");
                if (isFocused(n)) acts.add("focus");
                out.add(new Observation.Element(i + 1,
                        isPassword(n) ? "" : String.valueOf(textOf(n) == null ? "" : textOf(n)),
                        String.valueOf(descOf(n) == null ? "" : descOf(n)),
                        String.valueOf(classOf(n) == null ? "" : classOf(n)),
                        isClickable(n), isEditable(n), isFocused(n), isScrollable(n),
                        r == null ? 0 : r.left, r == null ? 0 : r.top,
                        r == null ? 0 : r.right, r == null ? 0 : r.bottom, acts));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /** The middle of an element, for a cursor that has to travel to it. */
    public int[] centerOf(int id) {
        try {
            AccessibilityNodeInfo n = node(id);
            Rect r = n == null ? null : box(n);
            if (r == null) return null;
            return new int[]{r.centerX(), r.centerY()};
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * The element whose own words are this name, or 0 when none is.
     *
     * A model that writes "press 2m" means the control labelled 2m, not element number 2m. The list it was given is
     * the authority, so the name is looked up there before the command is refused.
     */
    public synchronized int idFor(String name) {
        if (name == null) return 0;
        String want = name.trim().toLowerCase(java.util.Locale.ROOT);
        if (want.isEmpty()) return 0;
        for (int i = 0; i < labels.size(); i++) {
            String own = wordsOf(labels.get(i));
            if (own.equals(want)) return i + 1;
        }
        for (int i = 0; i < labels.size(); i++) {
            String own = wordsOf(labels.get(i));
            if (!own.isEmpty() && (own.startsWith(want) || own.contains(want))) return i + 1;
        }
        return 0;
    }

    /** The control's own words out of a rendered element line: '#28 [Button] "Start chat" @500,187' -> start chat. */
    private static String wordsOf(String line) {
        if (line == null) return "";
        int q1 = line.indexOf('"');
        int q2 = q1 < 0 ? -1 : line.indexOf('"', q1 + 1);
        String own = q1 >= 0 && q2 > q1 ? line.substring(q1 + 1, q2) : line;
        return own.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public synchronized String label(int id) {
        if (id < 1 || id > labels.size()) return "";
        return labels.get(id - 1);
    }

    /**
     * The smallest element that covers a point on the last screen read, as "#3 press Settings".
     * A coordinate tap uses this so the model is told what its point actually landed on.
     */
    public synchronized String at(float x, float y) {
        String best = "";
        long bestArea = Long.MAX_VALUE;
        for (int i = 0; i < nodes.size(); i++) {
            AccessibilityNodeInfo n = nodes.get(i);
            if (n == null) continue;
            Rect r = new Rect();
            try {
                n.getBoundsInScreen(r);
            } catch (Throwable t) {
                continue;
            }
            if (r.width() <= 0 || r.height() <= 0) continue;
            if (x < r.left || x > r.right || y < r.top || y > r.bottom) continue;
            long area = (long) r.width() * (long) r.height();
            if (area <= bestArea) {
                bestArea = area;
                best = "#" + (i + 1) + " " + labels.get(i);
            }
        }
        return best;
    }

    /** The element number at a point, 0 when the point is on nothing that was listed. */
    /**
     * The first-run and consent screens that stand in front of a task: Chrome's welcome and terms, the
     * "Got it" cards, the "Accept and continue" buttons. They are not the task and they are not a
     * failure; they are a door that needs opening once. This reads the screen and presses the obvious
     * way through, and says which one it pressed.
     */

    public synchronized String dumpForVoice(int maxElements) {
        int n = Math.min(nodes.size(), Math.max(1, maxElements));
        StringBuilder sb = new StringBuilder();
        Observation obs = lastObs;
        if (obs != null) sb.append(obs.line(android.os.SystemClock.uptimeMillis())).append('\n');
        for (int i = 0; i < n; i++) {
            String line = labels.get(i);
            // Each line is squeezed, not dropped: the number and the words are what the model needs.
            sb.append(line.length() > 160 ? line.substring(0, 160) + "…" : line).append('\n');
        }
        if (nodes.size() > n) {
            sb.append("(").append(nodes.size() - n).append(" more elements below; scroll or read again to see them)\n");
        }
        return sb.toString();
    }

    /**
     * The element the model meant by a name: a number, or 0 for none, or -1 when more than one element
     * matches and the name does not pick one. The choosing is in Target so it can be tested.
     */
    public synchronized int elementByName(String name) {
        try {
            return Target.pick(labels, name);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** True when element #id is already selected or checked: the state the model wanted is already true. */
    public synchronized boolean selected(int id) {
        try {
            if (id <= 0 || id > nodes.size()) return false;
            AccessibilityNodeInfo n = nodes.get(id - 1);
            if (n == null) return false;
            return n.isSelected() || n.isChecked();
        } catch (Throwable t) {
            return false;
        }
    }

    /** The class name of element #id, or null. Used to tell a button from a container. */
    public String classOfElement(int id) {
        try {
            AccessibilityNodeInfo n = node(id);
            if (n == null) return null;
            CharSequence c = classOf(n);
            return c == null ? null : c.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public synchronized int elementAt(float x, float y) {
        String s = at(x, y);
        if (s.isEmpty()) return 0;
        try {
            return Integer.parseInt(s.substring(1, s.indexOf(' ')));
        } catch (Throwable t) {
            return 0;
        }
    }

    private synchronized AccessibilityNodeInfo node(int id) {
        if (id < 1 || id > nodes.size()) return null;
        return nodes.get(id - 1);
    }

    /** A fingerprint of what is on screen, used to notice that an action did nothing. */
    public String signature() {
        AccessibilityNodeInfo root;
        try {
            root = getRootInActiveWindow();
        } catch (Throwable t) {
            root = null;
        }
        if (root == null) return "none";
        StringBuilder sb = new StringBuilder();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int n = 0;
        while (!queue.isEmpty() && n < 200) {
            AccessibilityNodeInfo x = queue.poll();
            if (x == null) continue;
            n++;
            Rect r = box(x);
            CharSequence t = textOf(x);
            if (t != null) sb.append(t);
            CharSequence cd = descOf(x);
            if (cd != null) sb.append(cd);
            sb.append(isChecked(x) ? '1' : '0')
                    .append(r == null ? -1 : r.top).append(',')
                    .append(r == null ? -1 : r.left).append(';');
            for (int i = 0; i < childCount(x); i++) {
                AccessibilityNodeInfo c = childOf(x, i);
                if (c != null) queue.add(c);
            }
        }
        return frontPackage() + ":" + sb.toString().hashCode() + ":" + n;
    }

    // ---------------------------------------------------------------- acting

    /** Stop, Pause, a takeover and a new goal all come through here: nothing in flight may count. */
    public static void invalidateGestures() {
        Gestures.invalidateAll();
    }

    private boolean gesture(final Path path, final long ms) {
        final Gestures g = new Gestures();
        Gestures.live(g);
        try {
            return Gestures.send(new Gestures.Dispatch() {
                @Override
                public boolean run(Gestures gg, long m) {
                    return realGesture(path, m, gg);
                }
            }, g, ms);
        } finally {
            Gestures.clearLive(g);
        }
    }

    private boolean realGesture(Path path, long ms, Gestures g) {
        try {
            // A ring where the touch is going, before it lands, so the owner can see it coming. It is
            // not touchable and never blocks the gesture.

            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, Math.max(1, ms));
            GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
            final CountDownLatch latch = new CountDownLatch(1);
            final java.util.concurrent.atomic.AtomicBoolean completed =
                    new java.util.concurrent.atomic.AtomicBoolean(false);
            boolean sent = dispatchGesture(gd, new GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gestureDescription) {
                    // A callback that arrives after the wait is over is a late answer: the record is
                    // already finished, so this cannot turn a timeout into a success.
                    if (!g.completed(System.currentTimeMillis()))
                        Journal.line("gesture: a late completed callback for a gesture that is "
                                + g.state() + ", so it does not count");
                    latch.countDown();
                }

                @Override
                public void onCancelled(GestureDescription gestureDescription) {
                    // Cancelled is not completed. It used to count down the same latch and the caller
                    // returned true either way, so a cancelled gesture was reported as a success.
                    if (!g.cancelled(System.currentTimeMillis()))
                        Journal.line("gesture: a late cancelled callback for a gesture that is "
                                + g.state() + ", so it does not count");
                    latch.countDown();
                }
            }, main);
            if (!sent) return false;
            g.accepted(System.currentTimeMillis());
            boolean answered = latch.await(Math.max(500, ms + 3000), TimeUnit.MILLISECONDS);
            if (!answered) {
                g.timedOut(System.currentTimeMillis());
                Journal.line("gesture: no answer from the phone within " + (ms + 3000)
                        + " ms, so it is treated as failed");
                return false;
            }
            if (g.state() == Gestures.State.CANCELLED)
                Journal.line("gesture: the phone cancelled it, so it is a failure");
            if (g.state() == Gestures.State.INVALIDATED)
                Journal.line("gesture: Stop, Pause or a takeover came in while it ran, so it does not count");
            return g.verified();
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean tap(float x, float y) {
        return gesture(pathOf(Paths.tap(x, y)), 60);
    }

    /** The Path a gesture dispatches, built from the same points the cursor animates over. */
    private static Path pathOf(java.util.List<Paths.Pt> points) {
        Path p = new Path();
        if (points == null || points.isEmpty()) return p;
        Paths.Pt first = points.get(0);
        float[] m = Paths.map(first.x, first.y, 0);
        p.moveTo(m[0], m[1]);
        for (int i = 1; i < points.size(); i++) {
            Paths.Pt q = points.get(i);
            float[] mm = Paths.map(q.x, q.y, 0);
            p.lineTo(mm[0], mm[1]);
        }
        if (points.size() == 1) {
            Paths.Pt q = points.get(0);
            p.lineTo(q.x + 1, q.y);
        }
        return p;
    }

    public boolean longPress(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        return gesture(p, 650);
    }

    public boolean swipe(float x1, float y1, float x2, float y2, long ms) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        return gesture(p, Math.max(80, ms));
    }

    public boolean key(int action) {
        try {
            return performGlobalAction(action);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Presses element #id, walking up to the nearest clickable parent if the node itself is not. */
    public synchronized String press(int id, boolean hold) {
        AccessibilityNodeInfo n = node(id);
        if (n == null) return "there is no element #" + id + ", read the screen again";
        Rect r = box(n);
        if (r == null || r.width() <= 0 || r.height() <= 0) return "element #" + id + " has no area on screen";
        // The ring first: a press by node action never goes through a gesture, so without this the
        // pointer only appeared for the presses that fell back to tapping.
        try {
            String what = label(id);
            Overlay.showPointer(this, r.centerX(), r.centerY(),
                    what == null || what.trim().isEmpty() ? "press " + id : "tap " + what.trim());
        } catch (Throwable ignored) {
        }
        if (!hold) {
            AccessibilityNodeInfo n2 = n;
            int guard = 0;
            while (n2 != null && !isClickable(n2) && guard++ < 6) {
                n2 = parentOf(n2);
            }
            if (n2 != null && isClickable(n2) && action(n2, AccessibilityNodeInfo.ACTION_CLICK)) {
                // The ring stays until the screen has changed or two seconds have passed, whichever is
                // longer, so it is long enough to be seen and photographed rather than guessed at.
                holdPointerUntilChanged(System.currentTimeMillis());
                return "pressed";
            }
            if (tap(r.centerX(), r.centerY())) return "pressed (by tapping its middle)";
            return "could not press #" + id;
        }
        return longPress(r.centerX(), r.centerY()) ? "held" : "could not hold #" + id;
    }

    /**
     * Waits for the screen to change after a press and keeps the ring up for at least two seconds, then
     * hides it. Called off the model's thread, so the wait costs nothing the model can see.
     */
    private void holdPointerUntilChanged(long startedAt) {
        try {
            new Thread(() -> {
                String before = signature();
                long waited = 0;
                while (waited < 3000) {
                    Screen.sleep(100);
                    waited = System.currentTimeMillis() - startedAt;
                    if (waited >= 2000 && before != null && !before.equals(signature())) break;
                }
                Overlay.extendPointer(300);
                Journal.line("overlay: pointer kept for " + waited + " ms");
            }, "pointer-hold").start();
        } catch (Throwable ignored) {
        }
    }

    /** The first field on the screen that can take text, focused or not. */
    private AccessibilityNodeInfo firstEditable() {
        for (int i = 0; i < nodes.size(); i++) {
            AccessibilityNodeInfo n = nodes.get(i);
            try {
                if (n != null && isEditable(n)) return n;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private AccessibilityNodeInfo focusedEditable() {
        try {
            AccessibilityNodeInfo f = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (f != null && f.isEditable()) return f;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Puts text into element #id, or into the focused field when id is 0. */
    public synchronized String type(int id, String text) {
        AccessibilityNodeInfo n;
        if (id > 0) {
            n = node(id);
            if (n == null) return "there is no element #" + id + ", read the screen again";
        } else {
            n = focusedEditable();
            if (n == null) {
                // Pressing a launcher widget or a search box often leaves nothing focused, and the old
                // answer was to give up. The field is still on the screen, so it is found and written
                // into directly, which is what a person does after tapping it.
                n = firstEditable();
                if (n == null) return "there is no text field on this screen; read it and name the field by number";
                Journal.line("type: nothing had focus, so the text went into the first text field on screen");
            }
        }
        AccessibilityNodeInfo f = n;
        int guard = 0;
        while (f != null && !isEditable(f) && guard++ < 4) {
            f = parentOf(f);
        }
        if (f == null || !isEditable(f)) {
            Rect r = box(n);
            if (r != null && r.width() > 0) {
                tap(r.centerX(), r.centerY());
                sleep(350);
                f = focusedEditable();
            }
            if (f == null) return "element #" + id + " is not a text field";
        }
        if (isPassword(f)) return "blocked: that is a password field, ask the owner instead";
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        action(f, AccessibilityNodeInfo.ACTION_FOCUS);
        action(f, AccessibilityNodeInfo.ACTION_SET_TEXT, b);
        sleep(200);
        if (holds(text)) return "typed, and the field shows it";
        if (paste(f, text) && holds(text)) return "typed by pasting, and the field shows it";
        // Last try: tap the field first, then set the text again.
        Rect r = box(f);
        if (r != null && r.width() > 0) {
            tap(r.centerX(), r.centerY());
            sleep(400);
            AccessibilityNodeInfo g = focusedEditable();
            if (g != null && !isPassword(g)) {
                action(g, AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                sleep(250);
                if (holds(text)) return "typed after tapping the field first";
            }
        }
        return "could not type: the field did not take the text";
    }

    /**
     * Presses a number on a keypad, one key at a time, and reads the screen back.
     *
     * Clock's timer is a keypad of digit buttons, not a text field: typing into it goes nowhere, which is how a
     * run sat on "Timer for 0 seconds" for seventy seconds. This presses the keys the screen actually has, and
     * says what the screen shows afterwards so the run can check the number before it starts anything.
     */
    public synchronized String pressKeys(String arg) {
        String digits = Keypad.digitsOf(arg);
        if (digits.isEmpty()) return "error: keys needs the number, like keys 700";
        int[] ids = Keypad.keysFor(digits, labels);
        if (ids == null) {
            return "hard: this screen has no key for every digit of " + digits
                    + ", so the number cannot be pressed here. Press a preset chip that matches, or type into a"
                    + " real text field if the screen has one.";
        }
        java.util.List<String> before = snapshot();
        StringBuilder pressed = new StringBuilder();
        for (int i = 0; i < ids.length; i++) {
            String r = press(ids[i], false);
            pressed.append(digits.charAt(i));
            if (r != null && r.startsWith("there is no element")) {
                return "hard: the keypad changed while pressing " + digits + ", so only " + pressed
                        + " was pressed. Read the screen and press the rest.";
            }
            sleep(120);
        }
        sleep(200);
        String change = diff(before, snapshot());
        Journal.line("keys: pressed " + digits + " as " + ids.length + " keys");
        if (change.isEmpty()) {
            return "pressed " + digits + " as keys, and the screen did not change: read it back and press a preset"
                    + " chip if one matches the number";
        }
        return "pressed " + digits + " as keys, and " + change;
    }

    /** Reads the focused field back and looks for the text in it. */
    private boolean holds(String text) {
        AccessibilityNodeInfo f = focusedEditable();
        if (f == null) return false;
        CharSequence t = textOf(f);
        String got = t == null ? "" : t.toString();
        String probe = text.length() > 24 ? text.substring(0, 24) : text;
        return !probe.isEmpty() && got.contains(probe);
    }

    private boolean paste(AccessibilityNodeInfo f, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(ClipData.newPlainText("freeslide", text));
            sleep(150);
            f.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            return f.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        } catch (Throwable t) {
            return false;
        }
    }

    /** A press, hold and move: how an icon is dragged on the home screen or into a folder. */
    public boolean drag(float x1, float y1, float x2, float y2, long ms) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x1 + 4, y1 + 4);
        p.lineTo(x2, y2);
        return gesture(p, Math.max(900, ms));
    }

    /** The numbered elements as JSON, for the local control API. */
    public synchronized String elementsJson() {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < nodes.size(); i++) {
            AccessibilityNodeInfo n = nodes.get(i);
            Rect r = box(n);
            if (r == null) continue;
            try {
                JSONObject o = new JSONObject();
                o.put("id", i + 1);
                CharSequence cls = classOf(n);
                o.put("class", cls == null ? "" : cls.toString());
                CharSequence t = textOf(n);
                o.put("text", t == null ? "" : t.toString());
                CharSequence d = descOf(n);
                o.put("desc", d == null ? "" : d.toString());
                o.put("x", r.centerX());
                o.put("y", r.centerY());
                o.put("clickable", isClickable(n));
                o.put("editable", isEditable(n));
                o.put("scrollable", isScrollable(n));
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        return arr.toString();
    }

    public synchronized String enter() {
        AccessibilityNodeInfo f = focusedEditable();
        if (f == null) return "no field has focus";
        if (action(f, AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())) return "entered";
        return "could not press enter";
    }

    public synchronized String scroll(boolean down) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            AccessibilityNodeInfo n = nodes.get(i);
            if (isScrollable(n)
                    && action(n, down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                                      : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                return "scrolled";
            }
        }
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int x = dm.widthPixels / 2;
        int from = (int) (dm.heightPixels * (down ? 0.72 : 0.28));
        int to = (int) (dm.heightPixels * (down ? 0.32 : 0.68));
        return swipe(x, from, x, to, 320) ? "scrolled (by swipe)" : "nothing scrollable here";
    }

    /**
     * Installed apps that could stand in for the one that was asked for.
     *
     * Only used to make a refusal useful: the run asked for an app that is not here, and the answer names what is.
     */
    private String installedAlternative(String asked) {
        try {
            String a = asked == null ? "" : asked.toLowerCase(java.util.Locale.ROOT);
            boolean talking = a.contains("whats") || a.contains("sms") || a.contains("messag") || a.contains("chat");
            if (!talking) return "";
            StringBuilder sb = new StringBuilder();
            PackageManager pm = getPackageManager();
            for (android.content.pm.ApplicationInfo ai : pm.getInstalledApplications(0)) {
                String p = ai.packageName == null ? "" : ai.packageName.toLowerCase(java.util.Locale.ROOT);
                if (!(p.contains("messag") || p.contains(".mms") || p.contains("sms"))) continue;
                if (pm.getLaunchIntentForPackage(ai.packageName) == null) continue;
                String label = Apps.label(this, ai.packageName);
                if (sb.indexOf(label) >= 0) continue;
                sb.append(sb.length() == 0 ? "" : ", ").append(label).append(" (").append(ai.packageName).append(')');
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** The element number of a timer column, by name, or 0 when that column is not on the screen. */
    public synchronized int timerColumnId(String which) {
        String want = which == null ? "" : which.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < labels.size(); i++) {
            String low = labels.get(i) == null ? "" : labels.get(i).toLowerCase(java.util.Locale.ROOT);
            if (!low.contains(want + "_text")) continue;
            return i + 1;
        }
        return 0;
    }

    /**
     * Which timer column is active: the first one whose label is not marked unavailable.
     *
     * The label marks an unavailable node with a trailing " n", not the word "disabled", so the old test never skipped
     * anything and every column looked available. Clock does not carry the active column in the tree at all, so this
     * answers only when there is one column to answer with, and the caller must not treat "" as a failure.
     */
    public synchronized String timerColumn() {
        for (String l : labels) {
            String low = l == null ? "" : l.toLowerCase(java.util.Locale.ROOT);
            if (low.endsWith(" n") || low.contains(" n ") || low.contains(" disabled")) continue;
            if (low.contains("hour_text")) return "hours";
            if (low.contains("minute_text")) return "minutes";
            if (low.contains("second_text")) return "seconds";
        }
        return "";
    }

    public String openApp(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            String asked = pkg == null ? "" : pkg.trim();
            Intent i = asked.isEmpty() ? null : pm.getLaunchIntentForPackage(asked);
            if (i == null) {
                // A name the owner would say, not a package: "Target", "WhatsApp", "Settings".
                // Guessing a package is what made the app answer "not installed" for an app that was.
                String found = bestPackage(asked);
                if (found == null && !ambiguousApps().isEmpty()) {
                    // More than one app fits the name. Guessing can open the wrong one, and every
                    // gesture after that lands in the wrong place.
                    StringBuilder sb = new StringBuilder("more than one app fits \"" + asked + "\": ");
                    for (int k = 0; k < ambiguousApps().size(); k++) {
                        if (k > 0) sb.append("; ");
                        sb.append(ambiguousApps().get(k));
                    }
                    sb.append(". Say which one by package name.");
                    Journal.line("open " + asked + ": " + ambiguousApps().size() + " apps fit, not opening any");
                    return sb.toString();
                }
                if (found != null) {
                    Journal.line("open " + asked + ": no package by that name, opened " + found);
                    i = pm.getLaunchIntentForPackage(found);
                    asked = found;
                }
            }
            if (i == null) {
                // An app that is not here is a refusal, not a browser search. On the owner's phone a run asked for
                // WhatsApp, which is not installed, was handed a Chrome search, then a Play Store listing, and spent
                // the whole task there while Messages sat installed. The refusal names what is installed instead, and
                // it says plainly that installing is not the way to do this task.
                String alternative = installedAlternative(asked);
                Journal.line("open " + asked + ": no app by that name is installed, so nothing was opened");
                return "error: no app called " + asked + " is installed on this phone, so nothing was opened"
                        + (alternative.isEmpty()
                        ? ". Nothing installed matches that name: use apps to see what is here, and do not install "
                        + "anything"
                        : ". Apps that are installed and could do this: " + alternative)
                        + ". Do not install anything: use an app that is already here";
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // A launch request being accepted is not the app coming forward. On the owner's phone a launch reported
            // done three times while the screen stayed on Settings, so every attempt is proved by a fresh read of
            // what is actually in front, and one more attempt is allowed before saying plainly that it did not work.
            for (int attempt = 1; attempt <= 2; attempt++) {
                startActivity(i);
                if (waitForPackage(asked, attempt == 1 ? 4000 : 7000)) {
                    Journal.line("open " + asked + ": in front after attempt " + attempt);
                    return "opened " + asked;
                }
                Journal.line("open " + asked + ": not in front after attempt " + attempt
                        + " (the screen shows " + foreground() + ")");
            }
            return "opened " + asked + " but the phone is showing " + foreground()
                    + ", so it did not come forward. Do not press anything expecting it to be there";
        } catch (Throwable t) {
            return "could not open " + pkg + ": " + t.getClass().getSimpleName();
        }
    }

    /**
     * The installed launchable app that best matches what was asked for, or null. A package name
     * matches exactly; otherwise the label or the package has to contain the words, and the
     * best match wins, so "Target" lands on the app called Target.
     */
    /** What the last name lookup found more than one of, so the answer can ask instead of guess. */
    private volatile java.util.List<String> lastAmbiguous = java.util.Collections.emptyList();

    public java.util.List<String> ambiguousApps() {
        return lastAmbiguous;
    }

    private String bestPackage(String query) {
        try {
            if (query == null || query.trim().isEmpty()) return null;
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            java.util.List<AppMatch.App> installed = new java.util.ArrayList<>();
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                if (ri.activityInfo == null) continue;
                installed.add(new AppMatch.App(ri.activityInfo.packageName,
                        clean(ri.loadLabel(pm), 60)));
            }
            // What was said, then the names that mean the same app: "الواتس" reaches WhatsApp.
            for (String name : Aliases.namesFor(query)) {
                AppMatch.Result r = AppMatch.resolve(name, installed);
                if (r.pkg != null) {
                    lastAmbiguous = java.util.Collections.emptyList();
                    if (!name.equalsIgnoreCase(query)) {
                        Journal.line("open " + query + ": " + name + " means " + r.pkg);
                    }
                    return r.pkg;
                }
                if (r.ambiguous()) {
                    lastAmbiguous = r.candidates;
                    return null;
                }
            }
            lastAmbiguous = java.util.Collections.emptyList();
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** A browser that is actually installed, or null. Checked against the phone, not assumed. */
    private String firstBrowser() {
        try {
            String[] known = {"com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser",
                    "com.brave.browser", "com.opera.browser", "com.microsoft.emmx", "com.android.browser"};
            PackageManager pm = getPackageManager();
            for (String p : known) {
                Intent i = pm.getLaunchIntentForPackage(p);
                if (i != null) return p;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Installed launchable apps whose name contains the query, as "Name = package". */
    public String apps(String query) {
        try {
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> all = pm.queryIntentActivities(main, 0);
            String q = query.toLowerCase().trim();
            StringBuilder sb = new StringBuilder();
            int shown = 0;
            for (ResolveInfo ri : all) {
                if (ri.activityInfo == null) continue;
                String label = clean(ri.loadLabel(pm), 40);
                String pkg = ri.activityInfo.packageName;
                if (!q.isEmpty() && !label.toLowerCase().contains(q) && !pkg.toLowerCase().contains(q)) continue;
                sb.append(label).append(" = ").append(pkg).append('\n');
                if (++shown >= 12) break;
            }
            if (shown == 0) return "no app matches \"" + query + "\"";
            return sb.toString();
        } catch (Throwable t) {
            return "could not list apps: " + t.getClass().getSimpleName();
        }
    }

    /**
     * The text of the element that has focus, as a label the gate can read. Enter is a send in a chat
     * field and a search in a search field, and the field itself is what tells them apart.
     */
    public synchronized String focusedLabel() {
        try {
            AccessibilityNodeInfo f = focusedEditable();
            if (f == null) return "";
            StringBuilder sb = new StringBuilder();
            CharSequence t = f.getText();
            if (t != null) sb.append(t);
            CharSequence d = f.getContentDescription();
            if (d != null && sb.indexOf(d.toString()) < 0) sb.append(' ').append(d);
            CharSequence h = f.getHintText();
            if (h != null && sb.indexOf(h.toString()) < 0) sb.append(' ').append(h);
            return clean(sb.toString(), 60);
        } catch (Throwable t) {
            return "";
        }
    }

    public boolean isPasswordFocused() {
        AccessibilityNodeInfo f = focusedEditable();
        return isPassword(f);
    }

    public static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    // ---------------------------------------------------------------- settling and change

    /**
     * Waits until the screen stops moving instead of sleeping a fixed time: it returns once the
     * phone has said nothing for quietMs, and never waits longer than maxMs. The clock is the
     * accessibility event stream, which is exactly the phone telling us something changed.
     */
    public boolean awaitSettled(long quietMs, long maxMs) {
        long start = System.currentTimeMillis();
        sleep(50);
        while (System.currentTimeMillis() - start < maxMs) {
            long quiet = System.currentTimeMillis() - Math.max(lastEventAt, start);
            if (quiet >= quietMs) return true;
            sleep(30);
        }
        return false;
    }

    /** The numbered element lines as they are now, for a before and after comparison. */
    public synchronized List<String> snapshot() {
        return new ArrayList<>(labels);
    }

    /** What appeared between two snapshots, in a few words, or empty when nothing readable did. */
    public static String diff(List<String> before, List<String> after) {
        if (before == null || after == null) return "";
        Set<String> old = new HashSet<>(before);
        List<String> added = new ArrayList<>();
        for (String s : after) {
            if (!old.contains(s)) added.add(s);
        }
        if (added.isEmpty()) return "";
        for (String s : added) {
            if (s.contains(" focused") && s.contains(" edit")) return "field now holds " + quoted(s);
        }
        for (String s : added) {
            if (s.contains(" on") && (s.contains("[CheckBox") || s.contains("[Switch") || s.contains("[RadioButton")))
                return "switched on " + quoted(s);
        }
        StringBuilder sb = new StringBuilder("new on screen: ");
        int n = 0;
        for (String s : added) {
            String t = quoted(s);
            if (t.isEmpty()) continue;
            if (n > 0) sb.append(", ");
            sb.append(t.length() > 40 ? t.substring(0, 40) + "..." : t);
            if (++n >= 3) break;
        }
        return n == 0 ? "screen changed" : sb.toString();
    }

    private static String quoted(String line) {
        int a = line.indexOf('"');
        if (a < 0) return "";
        int b = line.indexOf('"', a + 1);
        return b > a ? line.substring(a + 1, b) : "";
    }

    /** The panes of a split screen right now, top to bottom then left to right. Empty when full screen. */
    public List<Rect> panes() {
        List<Rect> out = new ArrayList<>();
        try {
            List<AccessibilityWindowInfo> wins = getWindows();
            if (wins == null || wins.size() < 2) return out;
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            long screen = (long) dm.widthPixels * dm.heightPixels;
            if (screen <= 0) return out;
            boolean divider = false;
            for (AccessibilityWindowInfo w : wins) {
                if (w == null) continue;
                if (w.getType() == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER) divider = true;
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                Rect r = new Rect();
                w.getBoundsInScreen(r);
                long area = (long) r.width() * r.height();
                // A real pane takes a share of the screen: not a dialog, not a floating window.
                if (area >= screen * 0.20 && area <= screen * 0.85) out.add(r);
            }
            if (out.size() < 2 && !(divider && out.size() == 1)) {
                out.clear();
                return out;
            }
            out.sort((x, y) -> x.top != y.top ? Integer.compare(x.top, y.top) : Integer.compare(x.left, y.left));
        } catch (Throwable t) {
            out.clear();
        }
        return out;
    }

    /** "split screen: top=com.a, bottom=com.b" for the prompt, or empty when the screen is whole. */
    public String splitNote() {
        List<Rect> p = panes();
        if (p.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("split screen: ");
        for (int i = 0; i < p.size() && i < 3; i++) {
            if (i > 0) sb.append(", ");
            sb.append(paneName(p, i)).append('=').append(packageIn(p.get(i)));
        }
        return sb.toString();
    }

    private static String paneName(List<Rect> panes, int i) {
        if (panes.size() < 2) return "pane";
        Rect a = panes.get(0);
        Rect b = panes.get(1);
        boolean sideBySide = Math.abs(b.centerX() - a.centerX()) > Math.abs(b.centerY() - a.centerY());
        if (sideBySide) return i == 0 ? "left" : "right";
        return i == 0 ? "top" : "bottom";
    }

    private String packageIn(Rect r) {
        try {
            List<AccessibilityWindowInfo> wins = getWindows();
            if (wins != null) {
                for (AccessibilityWindowInfo w : wins) {
                    if (w == null || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    Rect b = new Rect();
                    w.getBoundsInScreen(b);
                    if (b.equals(r)) {
                        AccessibilityNodeInfo root = w.getRoot();
                        CharSequence p = root == null ? null : root.getPackageName();
                        if (p != null && p.length() > 0) return p.toString();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "?";
    }

    /** Which pane a rect is in, for the element list, or empty when the screen is whole. */
    private String paneOf(Rect r, List<Rect> panes) {
        if (panes.size() < 2) return "";
        for (int i = 0; i < panes.size(); i++) {
            if (panes.get(i).contains(r.centerX(), r.centerY())) return paneName(panes, i);
        }
        return "";
    }

    // ---------------------------------------------------------------- screenshot

    public byte[] screenshotJpeg(int maxWidth, int quality) {
        return screenshotJpeg(maxWidth, quality, false);
    }

    /**
     * The screenshot, with the element numbers drawn on it when marks is true: the same #N the
     * model already has in the list, on the pixels, so a picture and the list cannot disagree.
     */
    public byte[] screenshotJpeg(int maxWidth, int quality, boolean marks) {
        // This app's own screen holds the owner's chat, not the task, so its picture is never taken and
        // never sent. The same rule covers a screen the phone will not name.
        Windows.Where front = where();
        if (!Gate.maySendScreen(front.kind)) {
            Journal.line("screenshot: not taken, the screen in front is " + front);
            return null;
        }
        final List<int[]> boxes = new ArrayList<>();
        if (marks) {
            synchronized (this) {
                for (int i = 0; i < nodes.size() && boxes.size() < 50; i++) {
                    AccessibilityNodeInfo n = nodes.get(i);
                    if (n == null) continue;
                    Rect r = new Rect();
                    try {
                        n.getBoundsInScreen(r);
                    } catch (Throwable t) {
                        continue;
                    }
                    if (r.width() > 0 && r.height() > 0) boxes.add(new int[]{i + 1, r.left, r.top, r.right, r.bottom});
                }
            }
        }
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<byte[]> out = new AtomicReference<>();
        TakeScreenshotCallback cb = new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult result) {
                try {
                    Bitmap bmp = Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(), result.getColorSpace());
                    result.getHardwareBuffer().close();
                    if (bmp != null) {
                        int fullW = bmp.getWidth();
                        int fullH = bmp.getHeight();
                        float scale = Math.min(1f, maxWidth / (float) fullW);
                        Bitmap scaled = scale < 1f
                                ? Bitmap.createScaledBitmap(bmp, (int) (fullW * scale), (int) (fullH * scale), true)
                                : bmp;
                        if (!boxes.isEmpty()) {
                            Bitmap drawable = scaled.copy(Bitmap.Config.ARGB_8888, true);
                            if (drawable != null) {
                                drawMarks(drawable, fullW, fullH, boxes);
                                scaled = drawable;
                            }
                        }
                        // A thumbnail difference is the only way to see a spinner, a video or a canvas: the
                        // fingerprint cannot, because none of them changes a node. It is a signal, never a proof.
                        byte[] thumb = thumb(scaled);
                        int diff = Pixels.diffPct(lastThumb, thumb);
                        lastDiffPct = diff;
                        lastThumb = thumb;
                        if (diff >= 0 && Pixels.moved(diff)) {
                            Journal.line("pixels: moved " + diff + "% since the last picture");
                        }
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);
                        out.set(baos.toByteArray());
                    }
                } catch (Throwable t) {
                    Journal.line("screenshot failed: " + t.getClass().getSimpleName());
                } finally {
                    latch.countDown();
                }
            }

            @Override
            public void onFailure(int errorCode) {
                Journal.line("screenshot failed, code " + errorCode);
                latch.countDown();
            }
        };
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, worker, cb);
            latch.await(5, TimeUnit.SECONDS);
        } catch (Throwable t) {
            Journal.line("screenshot unavailable: " + t.getClass().getSimpleName());
        }
        return out.get();
    }

    /** A 64 sample grey thumbnail: 8 by 8 cells, each the mean of its cell. */
    private static byte[] thumb(Bitmap bmp) {
        byte[] out = new byte[Pixels.SAMPLES];
        try {
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            for (int cy = 0; cy < 8; cy++) {
                for (int cx = 0; cx < 8; cx++) {
                    int x0 = cx * w / 8, x1 = Math.max(x0 + 1, (cx + 1) * w / 8);
                    int y0 = cy * h / 8, y1 = Math.max(y0 + 1, (cy + 1) * h / 8);
                    long sum = 0;
                    int n = 0;
                    for (int y = y0; y < y1; y += Math.max(1, (y1 - y0) / 4)) {
                        for (int x = x0; x < x1; x += Math.max(1, (x1 - x0) / 4)) {
                            int c = bmp.getPixel(x, y);
                            int g = (((c >> 16) & 0xFF) * 30 + ((c >> 8) & 0xFF) * 59 + (c & 0xFF) * 11) / 100;
                            sum += g;
                            n++;
                        }
                    }
                    out[cy * 8 + cx] = (byte) (n == 0 ? 0 : sum / n);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** A theme colour from the service's own context, for the drawing that happens off the UI thread. */
    private static int token(int colorRes) {
        Screen s = I;
        // Without the service there is no reading and nothing is drawn, so zero (no colour) is the
        // honest fallback rather than a colour written down here.
        return s == null ? 0 : s.getColor(colorRes);
    }

    /** Draws a numbered box on each element, so the picture carries the same numbers as the list. */
    private static void drawMarks(Bitmap bmp, int fullW, int fullH, List<int[]> boxes) {
        try {
            Canvas c = new Canvas(bmp);
            float sx = bmp.getWidth() / (float) fullW;
            float sy = bmp.getHeight() / (float) fullH;
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(2f);
            edge.setColor((token(R.color.danger) & ((1 << 24) - 1)) | (0xCC << 24));
            Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
            back.setStyle(Paint.Style.FILL);
            back.setColor((token(R.color.bg) & ((1 << 24) - 1)) | (0xE6 << 24));
            Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
            text.setColor(token(R.color.text));
            text.setTextSize(Math.max(18f, bmp.getWidth() / 40f));
            text.setFakeBoldText(true);
            for (int[] b : boxes) {
                float l = b[1] * sx, t = b[2] * sy, r = b[3] * sx, bo = b[4] * sy;
                c.drawRect(l, t, r, bo, edge);
                String tag = "#" + b[0];
                float tw = text.measureText(tag);
                float th = text.getTextSize() + 6f;
                float tx = Math.max(0f, Math.min(l, bmp.getWidth() - tw - 8f));
                float ty = Math.max(0f, Math.min(t, bmp.getHeight() - th));
                c.drawRect(tx, ty, tx + tw + 8f, ty + th, back);
                c.drawText(tag, tx + 4f, ty + th - 6f, text);
            }
        } catch (Throwable t) {
            Journal.line("marks not drawn: " + t.getClass().getSimpleName());
        }
    }
}
