package com.freeslide;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.ColorSpace;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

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

    /** Nodes of the newest dump; element #N is nodes.get(N-1). */
    private final List<AccessibilityNodeInfo> nodes = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();

    private static final int MAX_ELEMENTS = 90;
    private static final int MAX_CHARS = 5200;
    private static final int MAX_DEPTH = 12;

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        I = this;
        Journal.line("screen control on");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (I == this) I = null;
        Journal.line("screen control off");
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (I == this) I = null;
        super.onDestroy();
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

    private static boolean worthShowing(AccessibilityNodeInfo n) {
        if (n.isClickable() || n.isEditable() || n.isLongClickable() || n.isCheckable() || n.isScrollable()) return true;
        CharSequence t = n.getText();
        if (t != null && t.toString().trim().length() > 0) return true;
        CharSequence d = n.getContentDescription();
        return d != null && d.toString().trim().length() > 0;
    }

    private static String clean(CharSequence cs, int max) {
        if (cs == null) return "";
        String s = cs.toString().replace('\n', ' ').replace('\r', ' ').trim();
        while (s.contains("  ")) s = s.replace("  ", " ");
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    private String render(AccessibilityNodeInfo n, int id) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        StringBuilder sb = new StringBuilder();
        sb.append('#').append(id).append(' ');
        String cls = n.getClassName() == null ? "?" : n.getClassName().toString();
        int dot = cls.lastIndexOf('.');
        if (dot >= 0) cls = cls.substring(dot + 1);
        sb.append('[').append(cls).append(']');
        String text = clean(n.getText(), 80);
        String desc = clean(n.getContentDescription(), 50);
        String vid = n.getViewIdResourceName();
        if (!text.isEmpty()) sb.append(" \"").append(text).append('"');
        if (!desc.isEmpty() && !desc.equals(text)) sb.append(" desc=\"").append(desc).append('"');
        if (vid != null && !vid.isEmpty()) {
            int slash = vid.lastIndexOf('/');
            sb.append(" id=").append(slash >= 0 ? vid.substring(slash + 1) : vid);
        }
        sb.append(" @").append(r.centerX()).append(',').append(r.centerY());
        if (n.isClickable()) sb.append(" click");
        if (n.isEditable()) sb.append(" edit");
        if (n.isPassword()) sb.append(" password");
        if (n.isCheckable()) sb.append(n.isChecked() ? " on" : " off");
        if (n.isScrollable()) sb.append(" scroll");
        if (n.isFocused()) sb.append(" focused");
        return sb.toString();
    }

    /** Re-reads the screen and numbers its elements. Element ids are valid until the next dump. */
    public synchronized String dump() {
        nodes.clear();
        labels.clear();
        AccessibilityNodeInfo root;
        try {
            root = getRootInActiveWindow();
        } catch (Throwable t) {
            root = null;
        }
        if (root == null) return "(nothing readable: this app may block screen access)";

        StringBuilder sb = new StringBuilder();
        Set<String> seen = new HashSet<>();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        ArrayDeque<Integer> depth = new ArrayDeque<>();
        queue.add(root);
        depth.add(0);
        int chars = 0;
        while (!queue.isEmpty() && nodes.size() < MAX_ELEMENTS && chars < MAX_CHARS) {
            AccessibilityNodeInfo n = queue.poll();
            Integer dBox = depth.poll();
            int d = dBox == null ? 0 : dBox;
            if (n == null) continue;
            if (d > MAX_DEPTH) continue;
            Rect b = new Rect();
            n.getBoundsInScreen(b);
            if (worthShowing(n) && b.width() > 0 && b.height() > 0) {
                String line = render(n, nodes.size() + 1);
                if (seen.add(line)) {
                    nodes.add(n);
                    labels.add(line);
                    sb.append(line).append('\n');
                    chars += line.length();
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c;
                try {
                    c = n.getChild(i);
                } catch (Throwable t) {
                    c = null;
                }
                if (c != null) {
                    queue.add(c);
                    depth.add(d + 1);
                }
            }
        }
        if (nodes.isEmpty()) sb.append("(no labelled elements on this screen)\n");
        return sb.toString();
    }

    public synchronized int elementCount() {
        return nodes.size();
    }

    public synchronized String label(int id) {
        if (id < 1 || id > labels.size()) return "";
        return labels.get(id - 1);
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
            Rect r = new Rect();
            x.getBoundsInScreen(r);
            CharSequence t = x.getText();
            if (t != null) sb.append(t);
            CharSequence cd = x.getContentDescription();
            if (cd != null) sb.append(cd);
            sb.append(x.isChecked() ? '1' : '0').append(r.top).append(',').append(r.left).append(';');
            for (int i = 0; i < x.getChildCount(); i++) {
                AccessibilityNodeInfo c;
                try {
                    c = x.getChild(i);
                } catch (Throwable th) {
                    c = null;
                }
                if (c != null) queue.add(c);
            }
        }
        return frontPackage() + ":" + sb.toString().hashCode() + ":" + n;
    }

    // ---------------------------------------------------------------- acting

    private boolean gesture(Path path, long ms) {
        try {
            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, Math.max(1, ms));
            GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
            final CountDownLatch latch = new CountDownLatch(1);
            boolean sent = dispatchGesture(gd, new GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gestureDescription) {
                    latch.countDown();
                }

                @Override
                public void onCancelled(GestureDescription gestureDescription) {
                    latch.countDown();
                }
            }, main);
            if (!sent) return false;
            latch.await(3, TimeUnit.SECONDS);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean tap(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        return gesture(p, 60);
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
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (r.width() <= 0 || r.height() <= 0) return "element #" + id + " has no area on screen";
        if (!hold) {
            AccessibilityNodeInfo t = n;
            int guard = 0;
            while (t != null && !t.isClickable() && guard++ < 6) {
                try {
                    t = t.getParent();
                } catch (Throwable e) {
                    t = null;
                }
            }
            if (t != null && t.isClickable()) {
                try {
                    if (t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "pressed";
                } catch (Throwable ignored) {
                }
            }
            if (tap(r.centerX(), r.centerY())) return "pressed (by tapping its middle)";
            return "could not press #" + id;
        }
        return longPress(r.centerX(), r.centerY()) ? "held" : "could not hold #" + id;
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
            if (n == null) return "no field has focus, name the field by number";
        }
        AccessibilityNodeInfo f = n;
        int guard = 0;
        while (f != null && !f.isEditable() && guard++ < 4) {
            try {
                f = f.getParent();
            } catch (Throwable e) {
                f = null;
            }
        }
        if (f == null || !f.isEditable()) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if (r.width() > 0) {
                tap(r.centerX(), r.centerY());
                sleep(350);
                f = focusedEditable();
            }
            if (f == null) return "element #" + id + " is not a text field";
        }
        if (f.isPassword()) return "blocked: that is a password field, ask the owner instead";
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        try {
            f.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            if (f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) return "typed";
        } catch (Throwable ignored) {
        }
        return "could not put text in #" + id;
    }

    public synchronized String enter() {
        AccessibilityNodeInfo f = focusedEditable();
        if (f == null) return "no field has focus";
        try {
            if (f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())) return "entered";
        } catch (Throwable ignored) {
        }
        return "could not press enter";
    }

    public synchronized String scroll(boolean down) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            AccessibilityNodeInfo n = nodes.get(i);
            if (n.isScrollable()) {
                try {
                    if (n.performAction(down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                            : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) return "scrolled";
                } catch (Throwable ignored) {
                }
            }
        }
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int x = dm.widthPixels / 2;
        int from = (int) (dm.heightPixels * (down ? 0.72 : 0.28));
        int to = (int) (dm.heightPixels * (down ? 0.32 : 0.68));
        return swipe(x, from, x, to, 320) ? "scrolled (by swipe)" : "nothing scrollable here";
    }

    public String openApp(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) return "no app on this phone has the package " + pkg + "; use apps to look it up";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return "opened " + pkg;
        } catch (Throwable t) {
            return "could not open " + pkg + ": " + t.getClass().getSimpleName();
        }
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

    public boolean isPasswordFocused() {
        AccessibilityNodeInfo f = focusedEditable();
        return f != null && f.isPassword();
    }

    public static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    // ---------------------------------------------------------------- screenshot

    public byte[] screenshotJpeg(int maxWidth, int quality) {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<byte[]> out = new AtomicReference<>();
        TakeScreenshotCallback cb = new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult result) {
                try {
                    Bitmap bmp = Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(), result.getColorSpace());
                    result.getHardwareBuffer().close();
                    if (bmp != null) {
                        float scale = Math.min(1f, maxWidth / (float) bmp.getWidth());
                        Bitmap scaled = scale < 1f
                                ? Bitmap.createScaledBitmap(bmp, (int) (bmp.getWidth() * scale), (int) (bmp.getHeight() * scale), true)
                                : bmp;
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
}
