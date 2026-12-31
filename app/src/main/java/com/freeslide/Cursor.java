package com.freeslide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;

import java.util.List;

/**
 * One cursor layer over the whole screen: where the app is about to act, and what it is doing.
 *
 * It is a single full-screen window that never takes a touch and never takes focus, laid out in screen
 * coordinates with the insets removed, so the numbers it draws with are the numbers the gesture uses. The
 * arrow travels along the same path the gesture will dispatch, drawn from {@link Paths}, so the animation
 * cannot point somewhere the touch does not go.
 *
 * It only draws. It never dispatches anything, and it stops animating the moment nothing is happening, so
 * it costs nothing while the phone is idle.
 */
public final class Cursor {

    public static final int PLANNED = 0;
    public static final int EXECUTING = 1;
    public static final int VERIFIED = 2;
    public static final int FAILED = 3;
    public static final int CANCELLED = 4;

    private static volatile Cursor I;

    /** The app context the view is built with; the window itself belongs to the accessibility service. */
    private final Context app;
    private final CursorView view;
    /** How long the pointer stays at the point after the action, so a person can see where it went. */
    private static final long DWELL_MS = 1400;
    private final Runnable dwell = this::idleNow;
    private final Handler main = new Handler(Looper.getMainLooper());

    private volatile boolean cancelled = false;
    private volatile boolean visible = false;

    private Cursor(Context ctx) {
        app = ctx.getApplicationContext();
        view = new CursorView(app);
    }

    /**
     * The window manager that may add this layer.
     *
     * TYPE_ACCESSIBILITY_OVERLAY can only be added by the accessibility service itself: from the
     * application context addView throws and nothing is drawn. That is why the bar appeared and the
     * pointer never did, on a device round where every other part of the overlay worked.
     */
    private WindowManager wm() {
        Screen svc = Screen.I;
        if (svc == null) return null;
        return (WindowManager) svc.getSystemService(Context.WINDOW_SERVICE);
    }

    /** One layer, made once. */
    public static Cursor get(Context ctx) {
        Cursor c = I;
        if (c != null) return c;
        synchronized (Cursor.class) {
            if (I == null && ctx != null) I = new Cursor(ctx);
            return I;
        }
    }

    private WindowManager.LayoutParams params() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        try {
            lp.setFitInsetsTypes(0);
        } catch (Throwable ignored) {
        }
        return lp;
    }

    /** Every window call is made on the main thread: a window cannot be added from the agent thread. */
    private boolean onMain() {
        return Looper.myLooper() == Looper.getMainLooper();
    }

    private void show() {
        if (!onMain()) {
            main.post(this::show);
            return;
        }
        if (visible) return;
        WindowManager w = wm();
        if (w == null) {
            // No accessibility service, so there is no layer that may be drawn over another app. The
            // action still runs; only the pointer is missing, and the journal says why.
            Journal.line("cursor: no accessibility service, so the pointer cannot be drawn over another app");
            return;
        }
        try {
            w.addView(view, params());
            visible = true;
            Journal.line("cursor: the pointer layer is up");
        } catch (Throwable t) {
            Journal.line("cursor: the layer could not be added: " + Crash.firstLine(t));
        }
    }

    /** Show where it is going, travelling along the same path the gesture will take. */
    public void approach(final List<Paths.Pt> points, final String label, final long ms) {
        cancelled = false;
        main.removeCallbacks(dwell);
        main.post(() -> {
            show();
            view.setPath(points, label, ms);
        });
    }

    /** The action landed: a ripple at the point, and the arrow settles. */
    public void verified() {
        main.post(() -> {
            view.setState(VERIFIED);
            dwell();
        });
    }

    /** Keeps the pointer at the point for a moment after the action, then takes the layer away. */
    private void dwell() {
        main.removeCallbacks(dwell);
        main.postDelayed(dwell, DWELL_MS);
    }

    public void failed(final String why) {
        main.post(() -> {
            view.setState(FAILED);
            view.note(why);
            dwell();
        });
    }

    /** Stop the animation at once. Called by Stop, Pause, a takeover and a new instruction. */
    public void cancel() {
        cancelled = true;
        main.post(() -> {
            view.setState(CANCELLED);
            view.stopAnimation();
            dwell();
        });
    }

    public boolean cancelled() {
        return cancelled;
    }

    /** Nothing is happening: stop drawing and take the layer away. */
    public void idle() {
        if (!onMain()) {
            main.post(this::idleNow);
            return;
        }
        idleNow();
    }

    private void idleNow() {
        view.stopAnimation();
        if (!visible) return;
        try {
            WindowManager w = wm();
            if (w != null) w.removeView(view);
            Journal.line("cursor: the pointer layer came down");
        } catch (Throwable ignored) {
        }
        visible = false;
    }

    /** The drawing itself. */
    private static final class CursorView extends View {
        private final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trail = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ripple = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint chip = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF chipBox = new android.graphics.RectF();
        private final Path path = new Path();
        private final PathMeasure measure = new PathMeasure();
        private final Handler main = new Handler(Looper.getMainLooper());

        private float[] pos = new float[2];
        private float[] tan = new float[2];
        private String label = "";
        private String note = "";
        private int state = PLANNED;
        private long stateAt = System.currentTimeMillis();
        private String command = "";
        private long ms = 220;
        private float at = 1f;
        private boolean running = false;
        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                invalidate();
                if (state == PLANNED || state == EXECUTING) main.postDelayed(this, 16);
            }
        };

        CursorView(Context ctx) {
            super(ctx);
            setWillNotDraw(false);
            arrow.setStyle(Paint.Style.FILL);
            trail.setStyle(Paint.Style.STROKE);
            trail.setStrokeWidth(6f);
            ripple.setStyle(Paint.Style.STROKE);
            ripple.setStrokeWidth(4f);
            text.setStyle(Paint.Style.FILL);
            text.setTextSize(30f);
            chip.setStyle(Paint.Style.FILL);
        }

        void setPath(List<Paths.Pt> points, String what, long travelMs) {
            label = what == null ? "" : what;
            note = "";
            state = PLANNED;
            ms = Math.max(1, travelMs);
            path.reset();
            if (points != null) {
                for (int i = 0; i < points.size(); i++) {
                    Paths.Pt p = points.get(i);
                    if (i == 0) path.moveTo(p.x, p.y);
                    else path.lineTo(p.x, p.y);
                }
                if (points.size() == 1) {
                    Paths.Pt p = points.get(0);
                    path.lineTo(p.x + 1, p.y);
                }
            }
            measure.setPath(path, false);
            at = 0f;
            running = true;
            main.post(tick);
            invalidate();
        }

        void setState(int s) {
            state = s;
            stateAt = System.currentTimeMillis();
            invalidate();
        }

        /** Which command this is, so a hold can be told from a tap. */
        void command(String cmd) {
            command = cmd == null ? "" : cmd;
        }

        void note(String why) {
            note = why == null ? "" : why;
            invalidate();
        }

        void stopAnimation() {
            running = false;
            main.removeCallbacks(tick);
            invalidate();
        }

        private int colour() {
            switch (state) {
                case EXECUTING:
                    return getContext().getColor(R.color.accent);
                case VERIFIED:
                    return getContext().getColor(R.color.good);
                case FAILED:
                    return getContext().getColor(R.color.danger);
                case CANCELLED:
                    return getContext().getColor(R.color.text_dim);
                default:
                    return getContext().getColor(R.color.warn);
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int col = colour();
            arrow.setColor(col);
            trail.setColor(col);
            ripple.setColor(col);
            text.setColor(col);

            float len = measure.getLength();
            if (len > 0) {
                measure.getPosTan(len * Math.min(1f, at), pos, tan);
            } else {
                pos[0] = getWidth() / 2f;
                pos[1] = getHeight() / 2f;
            }

            // The trail: where it has been and where it is going, in the same space as the gesture.
            if (len > 0) {
                Path done = new Path();
                measure.getSegment(0, len * Math.min(1f, at), done, true);
                c.drawPath(done, trail);
            }

            // The arrow, pointing the way it is travelling.
            c.save();
            c.translate(pos[0], pos[1]);
            if (tan[0] != 0 || tan[1] != 0) {
                c.rotate((float) Math.toDegrees(Math.atan2(tan[1], tan[0])));
            }
            // A dot at the point, so there is something to see even before the arrow arrives, and a
            // larger arrow than the first version drew: at 34 px on a 1080-wide screen it was easy to miss.
            c.drawCircle(0, 0, 9f, arrow);
            Path a = new Path();
            a.moveTo(0, 0);
            a.lineTo(-54, 18);
            a.lineTo(-40, 0);
            a.lineTo(-54, -18);
            a.close();
            c.drawPath(a, arrow);
            c.restore();

            // The mark: the same point the gesture used, and the shape the state names. One at a time.
            String name;
            switch (state) {
                case VERIFIED:
                    name = "VERIFIED";
                    break;
                case FAILED:
                    name = "FAILED";
                    break;
                case CANCELLED:
                    name = "CANCELLED";
                    break;
                case EXECUTING:
                    name = "EXECUTING";
                    break;
                default:
                    name = "PLANNED";
            }
            Marks.Kind mark = Marks.forState(name, Marks.isLongPress(command));
            long age = System.currentTimeMillis() - stateAt;
            int alpha = (int) (255 * Marks.alpha(age));
            if (mark != Marks.Kind.NONE && alpha > 0) {
                float open = Marks.openness(age);
                ripple.setAlpha(alpha);
                arrow.setAlpha(alpha);
                float r = 18f + 22f * open;
                if (mark == Marks.Kind.RIPPLE) {
                    c.drawCircle(pos[0], pos[1], r, ripple);
                } else if (mark == Marks.Kind.RING) {
                    c.drawCircle(pos[0], pos[1], 30f, ripple);
                } else if (mark == Marks.Kind.CHECK) {
                    c.drawLine(pos[0] - 16, pos[1], pos[0] - 4, pos[1] + 12, trail);
                    c.drawLine(pos[0] - 4, pos[1] + 12, pos[0] + 18, pos[1] - 14, trail);
                } else if (mark == Marks.Kind.CROSS) {
                    c.drawLine(pos[0] - 14, pos[1] - 14, pos[0] + 14, pos[1] + 14, trail);
                    c.drawLine(pos[0] + 14, pos[1] - 14, pos[0] - 14, pos[1] + 14, trail);
                }
                ripple.setAlpha(255);
                arrow.setAlpha(255);
            }
            if (!label.isEmpty()) {
                // A chip behind the words, so the label reads on any screen underneath.
                float tw = text.measureText(label);
                float pad = 12f;
                chipBox.set(pos[0] + 18, pos[1] - 24 - text.getTextSize() - pad,
                        pos[0] + 18 + tw + pad * 2, pos[1] - 24 + pad);
                chip.setColor(getContext().getColor(R.color.surface));
                chip.setAlpha(230);
                c.drawRoundRect(chipBox, 14f, 14f, chip);
                chip.setAlpha(255);
                c.drawText(label, pos[0] + 24 + pad, pos[1] - 24, text);
            }
            if (!note.isEmpty()) {
                c.drawText(note, pos[0] + 24, pos[1] + 40, text);
            }

            // Advance the travel while planned; stop when it has arrived so an idle screen costs nothing.
            if (running && (state == PLANNED || state == EXECUTING)) {
                at += 16f / Math.max(1f, ms);
                if (at >= 1f) {
                    at = 1f;
                    if (state == PLANNED) {
                        state = EXECUTING;
                    } else {
                        running = false;
                    }
                }
            }
        }
    }
}
