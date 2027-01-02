package com.freeslide;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** The pill at the top of the screen while a task runs, and the card that asks before anything risky. */
public final class Overlay {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static LinearLayout root;
    private static TextView status;
    private static TextView ticker;
    private static LinearLayout askBox;
    private static TextView askText;
    private static Button allow;
    /** The question that is waiting, in the words a person reads, or null. */
    private static volatile String pending = null;
    /** The question's own layer, so nothing about the bar's size or position can hide it. */
    private static LinearLayout askWindow;
    private static TextView askWindowText;
    private static EditText reply;
    private static Button send;
    private static LinearLayout replyRow;
    private static Button deny;

    /** True while the call screen is up: the call has its own controls, so the floating bar goes. */
    private static volatile boolean mutedForCall = false;

    private static android.view.WindowManager wm;
    private static float downX, downY;
    private static int startX, startY;
    private static int lastX = -1, lastY = -1;

    private static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Keeps the window as wide as its content, or a fixed small width while a reply is being typed. */
    private static void size(LinearLayout box, int widthPx) {
        try {
            android.view.WindowManager.LayoutParams p =
                    (android.view.WindowManager.LayoutParams) box.getLayoutParams();
            if (p == null) return;
            p.width = widthPx;
            if (wm != null) wm.updateViewLayout(box, p);
        } catch (Throwable ignored) {
        }
    }

    private static volatile CountDownLatch latch;
    private static volatile AtomicBoolean answer;

    /** The context the overlay was built with, so its colours come from the theme's resources. */
    private static volatile Context appCtx;

    private static int res(int colorRes) {
        Context c = appCtx;
        return c == null ? res(R.color.on_accent) : c.getColor(colorRes);
    }

    /** A token's colour with an alpha applied: the mask is arithmetic on the token, not a colour. */
    private static int withAlpha(int colour, int alpha) {
        return (colour & ((1 << 24) - 1)) | ((alpha & 255) << 24);
    }

    /**
     * A small pill for one bar action: the token's own colour, tinted at low alpha so the control reads
     * as a button rather than as another word in the row. No colour literal is used; the alpha is
     * arithmetic on the token, the same way the bar's own background is built.
     */
    private static Button pill(Context ctx, String text, int colourRes) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setTextSize(11f);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setMinimumWidth(0);
        b.setMinimumHeight(0);
        b.setStateListAnimator(null);
        int h = dp(ctx, 10), v = dp(ctx, 2);
        b.setPadding(h, v, h, v);
        b.setTextColor(res(colourRes));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(ctx, 11));
        d.setColor(withAlpha(res(colourRes), 0x1A));
        b.setBackground(d);
        return b;
    }

    private static long lastFailAt = 0;
    private static boolean failLogged = false;

    private static boolean ensure(Context given) {
        if (given == null) return false;
        // The call screen is a screen of its own: a bar over it covers the first line of the transcript.
        if (mutedForCall) return false;
        if (root != null) return true;
        // TYPE_ACCESSIBILITY_OVERLAY can only be added by the accessibility service itself. Adding it
        // from the task service threw BadTokenException on every journal line.
        final Context ctx = Screen.I != null ? Screen.I : given;
        appCtx = ctx;
        wm = (android.view.WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return false;
        if (lastFailAt > 0 && System.currentTimeMillis() - lastFailAt < 15000) return false;

        LinearLayout box = new LinearLayout(ctx);
        replyRow = new LinearLayout(ctx);
        replyRow.setOrientation(LinearLayout.HORIZONTAL);
        replyRow.setVisibility(View.GONE);
        reply = new EditText(ctx);
        reply.setHint("Tell it something");
        reply.setTextColor(res(R.color.on_accent));
        reply.setHintTextColor(res(R.color.text_dim));
        reply.setTextSize(13f);
        reply.setSingleLine(true);
        send = pill(ctx, "Send", R.color.accent);
        send.setOnClickListener(v -> {
            String t = reply.getText().toString().trim();
            if (t.isEmpty()) return;
            Runner.tell(t);
            Journal.said("You: " + t);
            reply.setText("");
            replyRow.setVisibility(View.GONE);
            size(box, android.view.WindowManager.LayoutParams.WRAP_CONTENT);
            try {
                android.view.WindowManager.LayoutParams p = (android.view.WindowManager.LayoutParams) box.getLayoutParams();
                p.flags |= android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
                wm.updateViewLayout(box, p);
            } catch (Throwable ignored) {
            }
        });
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 14), dp(ctx, 9), dp(ctx, 14), dp(ctx, 9));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(ctx, 18));
        bg.setColor(withAlpha(res(R.color.surface), 0xF2));
        bg.setStroke(dp(ctx, 1), withAlpha(res(R.color.line), 0xFF));
        box.setBackground(bg);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView brand = new TextView(ctx);
        brand.setText("Freeslide");
        brand.setTextColor(res(R.color.accent));
        brand.setTextSize(11f);
        brand.setLetterSpacing(0.02f);
        GradientDrawable brandBg = new GradientDrawable();
        brandBg.setCornerRadius(dp(ctx, 10));
        brandBg.setColor(withAlpha(res(R.color.accent), 0x1A));
        brand.setBackground(brandBg);
        brand.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));

        TextView st = new TextView(ctx);
        st.setText("idle");
        st.setTextColor(res(R.color.on_accent));
        st.setTextSize(13f);
        st.setSingleLine(true);
        st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        st.setMaxWidth(dp(ctx, 150));

        Button pause = pill(ctx, "PAUSE", R.color.warn);
        pause.setOnClickListener(v -> {
            if (Runner.paused()) {
                Runner.requestResume();
                pause.setText("PAUSE");
                Journal.line("overlay: resume pressed");
            } else {
                Runner.requestPause();
                pause.setText("RESUME");
                Journal.line("overlay: pause pressed");
            }
        });

        Button stop = pill(ctx, "STOP", R.color.danger);
        stop.setOnClickListener(v -> SessionService.stopFromOverlay(ctx));

        // Always dismissible. A bar that cannot be taken away covers the chat and the buttons under
        // it, and the owner has no way back without it.
        Button close = new Button(ctx);
        close.setText("\u00d7");
        close.setTextSize(15f);
        close.setAllCaps(false);
        close.setMinWidth(0);
        close.setMinHeight(0);
        close.setMinimumWidth(0);
        close.setMinimumHeight(0);
        close.setTextColor(res(R.color.text_dim));
        close.setBackgroundColor(Color.TRANSPARENT);
        close.setContentDescription("Close the bar");
        close.setPadding(dp(ctx, 8), 0, dp(ctx, 4), 0);
        close.setOnClickListener(v -> {
            Journal.line("overlay: closed by hand");
            hide();
        });

        row.addView(brand, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(st, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(pause, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(stop, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(close, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Out of the way, without being gone. The bar folds to a dot, and the dot opens it again: a
        // control a person can use and a test can find, rather than a setting buried in a menu.
        Button fold = new Button(ctx);
        fold.setText("\u25cf");
        fold.setTextSize(11f);
        fold.setAllCaps(false);
        fold.setMinWidth(0);
        fold.setMinHeight(0);
        fold.setMinimumWidth(0);
        fold.setMinimumHeight(0);
        fold.setTextColor(res(R.color.text_dim));
        fold.setBackgroundColor(Color.TRANSPARENT);
        fold.setContentDescription("Hide the bar, leaving a dot");
        fold.setPadding(dp(ctx, 6), 0, dp(ctx, 6), 0);
        fold.setOnClickListener(v -> {
            boolean on = !Prefs.clean();
            Prefs.setClean(on);
            Journal.line("overlay: clean " + (on ? "on" : "off") + " from the bar");
            row.setVisibility(on ? View.GONE : View.VISIBLE);
            if (ticker != null) ticker.setVisibility(on ? View.GONE : View.VISIBLE);
        });
        row.addView(fold, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tk = new TextView(ctx);
        tk.setTextColor(res(R.color.text_dim));
        tk.setTextSize(11f);
        tk.setSingleLine(true);
        tk.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tk.setMaxWidth(dp(ctx, 200));

        LinearLayout ask = new LinearLayout(ctx);
        ask.setOrientation(LinearLayout.VERTICAL);
        ask.setVisibility(View.GONE);
        ask.setPadding(0, 14, 0, 0);

        TextView at = new TextView(ctx);
        at.setTextColor(res(R.color.warn));
        at.setTextSize(13f);
        at.setMaxWidth(dp(ctx, 240));

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button yes = pill(ctx, "Allow once", R.color.accent);
        yes.setContentDescription("Allow this action once");
        // These two were drawn and never wired: the question was shown in the bar as well as in its own window, and
        // the bar's copy of Allow once and Deny did nothing at all. A tap on STOP in the same bar worked, which is
        // what showed the window was fine and the buttons were not.
        yes.setOnClickListener(v -> answerAsk(true));
        Button no = pill(ctx, "Deny", R.color.danger);
        no.setContentDescription("Deny this action");
        no.setOnClickListener(v -> answerAsk(false));
        btns.addView(yes, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        btns.addView(no, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        ask.addView(at);
        ask.addView(btns);

        Button talk = pill(ctx, "Reply", R.color.accent);
        talk.setOnClickListener(v -> {
            replyRow.setVisibility(View.VISIBLE);
            size(box, dp(ctx, 300));
            try {
                android.view.WindowManager.LayoutParams p = (android.view.WindowManager.LayoutParams) box.getLayoutParams();
                p.flags &= ~android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
                wm.updateViewLayout(box, p);
            } catch (Throwable ignored) {
            }
            reply.requestFocus();
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(reply, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        row.addView(talk, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        replyRow.addView(reply, new LinearLayout.LayoutParams(dp(ctx, 210), LinearLayout.LayoutParams.WRAP_CONTENT));
        replyRow.addView(send, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        box.addView(row);
        box.addView(tk);
        box.addView(replyRow);
        box.addView(ask);

        // Drag by the label or the ticker. Buttons keep their own taps.
        android.view.View.OnTouchListener drag = (v, e) -> {
            android.view.WindowManager.LayoutParams p =
                    (android.view.WindowManager.LayoutParams) box.getLayoutParams();
            if (p == null) return false;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = p.x;
                    startY = p.y;
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    p.x = Math.max(0, startX + (int) (e.getRawX() - downX));
                    p.y = Math.max(0, startY + (int) (e.getRawY() - downY));
                    lastX = p.x;
                    lastY = p.y;
                    if (wm != null) {
                        try {
                            wm.updateViewLayout(box, p);
                        } catch (Throwable ignored) {
                        }
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    lastX = p.x;
                    lastY = p.y;
                    Prefs.setBarY(p.y);
                    Journal.line("overlay: put at screen " + p.x + "," + p.y);
                    return true;
            }
            return false;
        };
        brand.setOnTouchListener(drag);
        tk.setOnTouchListener(drag);
        brand.setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 14), dp(ctx, 4));

        android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = lastX >= 0 ? lastX : dp(ctx, 12);
        // Where the owner last left it, so the bar does not jump back to the top every time.
        lp.y = lastY >= 0 ? lastY : (Prefs.barY() >= 0 ? Prefs.barY() : dp(ctx, 40));
        try {
            wm.addView(box, lp);
        } catch (Throwable t) {
            lastFailAt = System.currentTimeMillis();
            if (!failLogged) {
                failLogged = true;
                Journal.line("overlay unavailable: " + t.getClass().getSimpleName()
                        + " (the card is skipped, the task carries on)");
            }
            return false;
        }
        // Where the bar's own stop button is, in the log, so a test can press it and a run can show
        // that pressing it did something.
        box.post(() -> {
            try {
                int[] b = new int[2];
                stop.getLocationOnScreen(b);
                Journal.line("overlay: stop at " + (b[0] + stop.getWidth() / 2) + ","
                        + (b[1] + stop.getHeight() / 2));
            } catch (Throwable ignored) {
            }
        });
        // The clean view: the bar itself out of the way, while the card that asks a question still
        // shows, because a question nobody can see is worse than no question.
        if (Prefs.clean()) {
            // Folded: the row and the ticker are out of the way, and a small dot is left in their place
            // so the bar can be brought back without going into Settings.
            row.setVisibility(View.GONE);
            tk.setVisibility(View.GONE);
            Button dot = new Button(ctx);
            dot.setText("\u25cf");
            dot.setTextSize(12f);
            dot.setAllCaps(false);
            dot.setMinWidth(0);
            dot.setMinHeight(0);
            dot.setMinimumWidth(0);
            dot.setMinimumHeight(0);
            dot.setTextColor(res(R.color.warn));
            dot.setContentDescription("Show the bar again");
            dot.setBackgroundColor(Color.TRANSPARENT);
            dot.setOnClickListener(v -> {
                Prefs.setClean(false);
                Journal.line("overlay: clean off from the dot");
                row.setVisibility(View.VISIBLE);
                tk.setVisibility(View.VISIBLE);
                dot.setVisibility(View.GONE);
            });
            box.addView(dot, 0, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        root = box;
        status = st;
        ticker = tk;
        askBox = ask;
        askText = at;
        allow = yes;
        deny = no;
        return true;
    }

    /**
     * Takes the bar away after a while, but only if it still says this. A session that ends leaves
     * "voice off" behind it, and that bar should not sit over the app for the rest of the day.
     */
    public static void hideAfter(final String text, final int ms) {
        MAIN.postDelayed(() -> {
            try {
                if (status != null && text.contentEquals(status.getText())) {
                    Journal.line("overlay: taken away after " + ms + "ms (" + text + ")");
                    hide();
                }
            } catch (Throwable ignored) {
            }
        }, ms);
    }

    private static Pointer dot;
    private static android.view.WindowManager dotWm;

    /**
     * Shows the cursor at a point on the screen for a moment, so the owner can see where a touch is
     * going before it lands: an arrow whose tip is on the point, with the app's name and what it is
     * doing on a rounded label beside it. It is not touchable and it never blocks anything.
     */
    public static void showPointer(final Context ctx, final int x, final int y) {
        showPointer(ctx, x, y, "");
    }

    public static void showPointer(final Context ctx, final int x, final int y, final String what) {
        if (ctx == null) return;
        MAIN.post(() -> {
            try {
                int density = (int) ctx.getResources().getDisplayMetrics().density;
                // Only the arrow is drawn here. The words that go with it belong to the bar's step
                // line, which the owner asked to keep as the one place the next action is written.
                int w = 34 * density;
                int h = 34 * density;
                if (dot == null) {
                    dot = new Pointer(ctx);
                    dotWm = (android.view.WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
                    android.view.WindowManager.LayoutParams p = new android.view.WindowManager.LayoutParams(
                            w, h,
                            android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                    | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                            android.graphics.PixelFormat.TRANSLUCENT);
                    p.gravity = Gravity.TOP | Gravity.START;
                    p.x = x - Math.round(dot.tipX());
                    p.y = y - Math.round(dot.tipY());
                    dotWm.addView(dot, p);
                } else {
                    android.view.WindowManager.LayoutParams p =
                            (android.view.WindowManager.LayoutParams) dot.getLayoutParams();
                    p.width = w;
                    p.height = h;
                    p.x = x - Math.round(dot.tipX());
                    p.y = y - Math.round(dot.tipY());
                    dotWm.updateViewLayout(dot, p);
                    dot.setVisibility(View.VISIBLE);
                }
                Journal.line("overlay: pointer at " + x + "," + y + " (cursor)"
                        + (what == null || what.isEmpty() ? "" : ", \"" + what + "\""));
                // The caption lives in the bar's step line, so the arrow itself carries no words.
                if (what != null && !what.trim().isEmpty() && SessionService.overlayReady()) {
                    Overlay.showLine(ctx, what.trim());
                }
                extendPointer(2000);
                Journal.line("overlay: pointer shown for 2000 ms");
            } catch (Throwable t) {
                Journal.line("overlay: no pointer (" + t.getClass().getSimpleName() + ")");
            }
        });
    }

    /** Keeps the ring up for at least this long from now, replacing any earlier timer. */
    public static void extendPointer(final long ms) {
        MAIN.post(() -> {
            if (pointerToken != null) MAIN.removeCallbacks(pointerToken);
            pointerToken = Overlay::hidePointer;
            MAIN.postDelayed(pointerToken, Math.max(200, ms));
            Journal.line("overlay: pointer stays for " + ms + " ms");
        });
    }

    private static Runnable pointerToken;

    private static void hidePointer() {
        try {
            if (dot != null) dot.setVisibility(View.GONE);
        } catch (Throwable ignored) {
        }
    }

    public static void showStatus(Context ctx, String text) {
        MAIN.post(() -> {
            if (ensure(ctx) && status != null) status.setText(text);
        });
    }

    public static void showLine(Context ctx, String text) {
        MAIN.post(() -> {
            if (ensure(ctx) && ticker != null) ticker.setText(text.length() > 110 ? text.substring(0, 110) : text);
        });
    }

    public static void cancelAsk() {
        AtomicBoolean a = answer;
        CountDownLatch l = latch;
        if (a != null) a.set(false);
        if (l != null) l.countDown();
        MAIN.post(() -> {
            if (askBox != null) askBox.setVisibility(View.GONE);
        });
    }

    /** The call screen is up, so the floating bar goes until it closes. */
    public static void muteForCall() {
        mutedForCall = true;
        hide();
        Journal.line("overlay: the call screen is up, so the floating bar is away");
    }

    /** The call closed: the bar may come back on the next line the run has to say. */
    public static void unmuteAfterCall() {
        mutedForCall = false;
        Journal.line("overlay: the call closed, so the floating bar is back");
    }

    /** The question a run is waiting on, in the same words the card shows, or null when nothing waits. */
    /**
     * Watches the card while it waits: if the app can no longer read the screen, the card cannot be answered.
     *
     * Three misses two seconds apart, so a single moment with no named window during a transition is not enough.
     */
    private static void startWatchdog(final CountDownLatch waiting) {
        final int[] misses = {0};
        Runnable check = new Runnable() {
            public void run() {
                if (latch != waiting) return;
                boolean canSee = Screen.I != null;
                String front = "";
                try {
                    front = canSee ? Screen.I.foreground() : "";
                } catch (Throwable ignored) {
                }
                // The app being in front is not a screen that cannot be read: it is the screen where the question can
                // be answered. Counting it as a miss ended the question the app had just stepped aside for, twice on
                // the owner's phone, with the run stopping under the owner's finger.
                boolean appInFront = com.freeslide.MainActivity.open;
                String own = "";
                try {
                    own = canSee ? Screen.I.ownPackage() : "";
                } catch (Throwable ignored) {
                }
                boolean ownFront = own != null && !own.isEmpty() && front != null && front.startsWith(own);
                if (appInFront || ownFront || (canSee && front != null && !front.isEmpty())) {
                    misses[0] = 0;
                } else {
                    misses[0]++;
                }
                if (misses[0] >= 3) {
                    screenGoneWhileAsking = true;
                    Journal.line("ask: the screen cannot be read any more with the card up, so the question ends and the "
                            + "run stops");
                    try {
                        dropAskWindow();
                        if (askBox != null) askBox.setVisibility(View.GONE);
                    } catch (Throwable ignored) {
                    }
                    waiting.countDown();
                    try {
                        com.freeslide.SessionService.refreshNotice();
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                MAIN.postDelayed(this, 2000L);
            }
        };
        MAIN.postDelayed(check, 2000L);
    }

    /**
     * Screen control went away while a card was up.
     *
     * A TYPE_ACCESSIBILITY_OVERLAY window dies with the service: the card stays drawn, stops taking touches, and taps
     * fall through to the app underneath. The owner then sees an approval question he cannot answer and a STOP he
     * cannot press, which is the worst state this app can be in. So the card is taken away and the notice says where
     * the question can still be answered.
     */
    public static void screenControlGone() {
        if (latch == null) return;
        // Two seconds of grace: Android hands the service back by itself after a restart often enough that ending a
        // question on the first callback would be wrong. If it is still gone after that, the card can never be
        // answered, so the run ends now rather than sitting for two minutes in front of a picture of a question.
        try {
            MAIN.postDelayed(() -> {
                if (Screen.I != null) {
                    Journal.line("ask: screen control came back inside the grace, so the card stays up");
                    return;
                }
                final CountDownLatch l = latch;
                if (l == null) return;
                screenGoneWhileAsking = true;
                Journal.line("ask: screen control stayed off with the card up, so the question ends and the run stops");
                try {
                    dropAskWindow();
                } catch (Throwable ignored) {
                }
                l.countDown();
                try {
                    com.freeslide.SessionService.refreshNotice();
                } catch (Throwable ignored) {
                }
            }, 2000L);
        } catch (Throwable ignored) {
        }
    }

    /** True while a card is up and waiting for an answer. */
    public static boolean asking() {
        return latch != null && pending != null;
    }

    public static String pendingAsk() {
        return latch != null ? pending : null;
    }

    /**
     * Answers the question that is up, from the app or from the notification's own screen. False when
     * nothing was waiting, so a stray tap cannot answer a question that has already gone.
     */
    public static boolean answerAsk(boolean yes) {
        final AtomicBoolean a = answer;
        final CountDownLatch l = latch;
        Journal.line("ask: answered " + (yes ? "allow once" : "deny") + " from the app or the shade, "
                + (l == null ? "but nothing was waiting" : "releasing the wait"));
        if (a == null || l == null) return false;
        a.set(yes);
        pending = null;
        l.countDown();
        MAIN.post(Overlay::dropAskWindow);
        return true;
    }

    /**
     * The question in its own layer, centered over whatever app is in front.
     *
     * The ask used to live inside the floating bar, which is wrap-content, draggable and remembered at
     * whatever y the owner left it: a question in there can be off the top of the screen or behind the
     * app being worked in, and a question nobody can see is not a question. This is a layer of its own.
     */
    private static void raise(final Context ctx, String words) {
        try {
            if (wm == null) return;
            if (askWindow == null) {
                LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(ctx, 18), dp(ctx, 14), dp(ctx, 18), dp(ctx, 14));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(ctx, 16));
                bg.setColor(res(R.color.surface));
                card.setBackground(bg);
                askWindowText = new TextView(ctx);
                askWindowText.setTextColor(res(R.color.text));
                askWindowText.setTextSize(15f);
                askWindowText.setMaxWidth(dp(ctx, 300));
                card.addView(askWindowText);
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                Button yesBtn = pill(ctx, "Allow once", R.color.accent);
                yesBtn.setContentDescription("Allow this action once");
                Button noBtn = pill(ctx, "Deny", R.color.danger);
                noBtn.setContentDescription("Deny this action");
                yesBtn.setOnClickListener(v -> answerAsk(true));
                noBtn.setOnClickListener(v -> answerAsk(false));
                row.addView(yesBtn);
                row.addView(noBtn);
                card.addView(row);
                askWindow = card;
            }
            askWindowText.setText(words);
            android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                    android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.CENTER;
            if (askWindow.getParent() == null) {
                wm.addView(askWindow, lp);
                Journal.line("overlay: the question is up in its own layer");
            } else {
                wm.updateViewLayout(askWindow, lp);
            }
        } catch (Throwable t) {
            Journal.line("overlay: the question could not be raised: " + Crash.firstLine(t));
        }
    }

    private static void dropAskWindow() {
        LinearLayout card = askWindow;
        if (card == null) return;
        try {
            android.view.WindowManager w = wm;
            if (w != null) w.removeView(card);
        } catch (Throwable ignored) {
        }
    }

    /** Blocks the agent thread until the owner answers, or denies after 120s. */
    /** Set when the owner stops the run while a question is up: stopping is not the same as saying no. */
    private static volatile boolean stoppedWhileAsking = false;

    /** Set when the card was never answered, so the journal can say that instead of calling it a denial. */
    public static volatile boolean askTimedOut = false;

    /** Set when screen control stayed off with a card up: the question cannot be answered, so the run ends. */
    public static volatile boolean screenGoneWhileAsking = false;

    public static int confirm(Context ctx, String reason) {
        askTimedOut = false;
        screenGoneWhileAsking = false;
        final CountDownLatch l = new CountDownLatch(1);
        final AtomicBoolean yes = new AtomicBoolean(false);
        stoppedWhileAsking = false;
        latch = l;
        answer = yes;
        MAIN.post(() -> {
            if (!ensure(ctx)) {
                l.countDown();
                return;
            }
            size(root, dp(ctx, 280));
            if (askText != null) askText.setText(reason);
            if (askBox != null) askBox.setVisibility(View.VISIBLE);
            pending = reason;
            raise(ctx, reason);
            // The shade carries the same two answers, because the card is an accessibility window and a tap injected
            // by another service may never reach it. A notification's buttons are answered by the app itself.
            com.freeslide.SessionService.refreshNotice();
            if (root != null) {
                // A card that is waiting for an answer and is not on screen is the worst of both: the
                // task stops and the owner sees nothing. Record where it is so that can be checked.
                int[] at = new int[2];
                try {
                    root.getLocationInWindow(at);
                } catch (Throwable ignored) {
                }
                Journal.line("overlay: asking at layer " + at[0] + "," + at[1] + " size " + root.getWidth() + "x"
                        + root.getHeight() + (root.isShown() ? " shown" : " not shown"));
                if (allow != null) {
                    // Where the button actually is, after layout. A card that is shown but cannot be
                    // answered is the same as no card at all.
                    root.post(() -> {
                        int[] b = new int[2];
                        try {
                            // In-window, then the window's own screen offset: the same space a tap uses. The old
                            // number was in a different space from the one anything consumes, which sent the tester
                            // to the wrong place on the screen.
                            allow.getLocationInWindow(b);
                            int[] win = new int[2];
                            try {
                                root.getLocationOnScreen(win);
                            } catch (Throwable ignored) {
                            }
                            b[0] += win[0];
                            b[1] += win[1];
                        } catch (Throwable ignored) {
                        }
                        Journal.line("overlay: allow at layer " + (b[0] + allow.getWidth() / 2) + ","
                                + (b[1] + allow.getHeight() / 2));
                    });
                }
            }
            if (allow != null) allow.setOnClickListener(v -> {
                yes.set(true);
                askBox.setVisibility(View.GONE);
                l.countDown();
            });
            if (deny != null) deny.setOnClickListener(v -> {
                yes.set(false);
                askBox.setVisibility(View.GONE);
                l.countDown();
            });
        });
        // A watchdog, because neither a service callback nor a step boundary is reached while a card is up. On the
        // owner's phone screen control was switched off with the card up, and the card sat there for thirty-four
        // seconds: the run was parked in WAITING_APPROVAL, which never passes a step boundary, and Android disabling
        // the service does not have to destroy it.
        startWatchdog(l);
        try {
            // No answer is not a denial. The owner may be away, or the card may not be reachable at all, and the
            // journal said "deny" for both, which reads as him having refused something he never saw.
            if (!l.await(120, TimeUnit.SECONDS)) askTimedOut = true;
        } catch (InterruptedException ignored) {
        }
        latch = null;
        answer = null;
        pending = null;
        MAIN.post(() -> {
            if (askBox != null) askBox.setVisibility(View.GONE);
            dropAskWindow();
        });
        if (screenGoneWhileAsking) return -2;
        return stoppedWhileAsking ? -1 : (yes.get() ? 1 : 0);
    }

    /**
     * The app is open in front of a question: take the overlay away so the app's own buttons can be pressed.
     *
     * The floating card and its question window are accessibility windows, and a tap that lands on them is a tap the
     * app never sees. On the owner's phone the tester opened Freeslide with a question waiting and tapped the app's own
     * Allow once, and nothing happened: the overlay was still drawn over the same strip of screen. The question is not
     * lost here. It is still waiting, and the app draws it with the same two answers.
     */
    public static void stepAsideForApp() {
        if (latch == null) return;
        try {
            MAIN.post(() -> {
                dropAskWindow();
                if (askBox != null) askBox.setVisibility(View.GONE);
            });
            Journal.line("ask: the app is in front, so the overlay question stepped aside for the app's own buttons");
        } catch (Throwable ignored) {
        }
    }

    public static void hide() {
        // A question that outlives its run is worse than no question: the card stays up, the next task
        // shows an ask nobody is waiting on, and the run that asked sits blocked. Everything goes here.
        if (latch != null) stoppedWhileAsking = true;
        pending = null;
        final CountDownLatch waiting = latch;
        final AtomicBoolean answerNow = answer;
        if (answerNow != null) answerNow.set(false);
        if (waiting != null) waiting.countDown();
        MAIN.post(Overlay::dropAskWindow);
        MAIN.post(() -> {
            LinearLayout box = root;
            if (box == null) return;
            try {
                android.view.WindowManager wm = (android.view.WindowManager)
                        box.getContext().getSystemService(Context.WINDOW_SERVICE);
                if (wm != null) wm.removeView(box);
            } catch (Throwable ignored) {
            }
            root = null;
            status = null;
            ticker = null;
            askBox = null;
        });
    }
}
