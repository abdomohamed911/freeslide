package com.freeslide;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * The orb: one custom view that draws the look {@link Orb} decides, and nothing else.
 *
 * It holds no state of its own beyond the current look and the level it was handed, so the shape on
 * screen can only be what the call is really doing. Every animator is stopped when the view is detached
 * or not visible, and under reduced motion nothing spins, morphs or slides: the shape swaps and the
 * caption still changes.
 */
public final class OrbView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path blob = new Path();

    private Orb.Look look = Orb.look("SETUP");
    private float level = 0f;
    private float phase = 0f;
    private boolean reduced = false;
    private ValueAnimator spin;
    private ValueAnimator morph;

    public OrbView(Context c) {
        super(c);
        init();
    }

    public OrbView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    private void init() {
        paint.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(4));
        ring.setStrokeCap(Paint.Cap.ROUND);
        try {
            float scale = Settings.Global.getFloat(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            reduced = Motion.reduced(scale);
        } catch (Throwable ignored) {
            reduced = false;
        }
    }

    /** The look to draw. Called with {@code Orb.look(state)} and nothing else. */
    public void setLook(Orb.Look next) {
        if (next == null) next = Orb.look("ERROR");
        boolean changed = look == null || look.shape != next.shape;
        look = next;
        if (changed) restart();
        invalidate();
    }

    public Orb.Look look() {
        return look;
    }

    /** The microphone or output level, 0 to 1, from the audio path that already exists. */
    public void setLevel(float l) {
        level = Orb.level(l);
        if (look != null && (look.followsMicrophone || look.followsOutput)) invalidate();
    }

    public boolean reducedMotion() {
        return reduced;
    }

    private void restart() {
        stopAnimators();
        if (look == null || reduced) return;
        if (look.spinPeriodMs > 0) {
            spin = ValueAnimator.ofFloat(0f, 360f);
            spin.setDuration(look.spinPeriodMs);
            spin.setRepeatCount(ValueAnimator.INFINITE);
            spin.setInterpolator(new LinearInterpolator());
            spin.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            spin.start();
        } else if (look.shape == Orb.Shape.BLOB) {
            morph = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
            morph.setDuration(4000);
            morph.setRepeatCount(ValueAnimator.INFINITE);
            morph.setInterpolator(new LinearInterpolator());
            morph.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            morph.start();
        }
    }

    private void stopAnimators() {
        if (spin != null) {
            spin.cancel();
            spin = null;
        }
        if (morph != null) {
            morph.cancel();
            morph = null;
        }
    }

    /**
     * The call has ended: the orb shrinks and fades out, and the callback runs when it has. Under reduced
     * motion it simply goes.
     */
    public void shrinkOut(final Runnable after) {
        stopAnimators();
        if (reduced) {
            setAlpha(0f);
            if (after != null) after.run();
            return;
        }
        animate().scaleX(0.6f).scaleY(0.6f).alpha(0f).setDuration(Motion.MOVE).withEndAction(() -> {
            if (after != null) after.run();
        }).start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimators();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility != VISIBLE) stopAnimators();
        else restart();
    }

    private int token(String name) {
        int id;
        if (Orb.WARN.equals(name)) id = R.color.warn;
        else if (Orb.DANGER.equals(name)) id = R.color.danger;
        else if (Orb.DIM.equals(name)) id = R.color.text_dim;
        else id = R.color.accent;
        return getContext().getColor(id);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (look == null) return;
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) / 2f - dp(10);
        int colour = token(look.colour);

        switch (look.shape) {
            case GONE:
                return;
            case SPIN: {
                box.set(cx - radius, cy - radius, cx + radius, cy + radius);
                ring.setColor(colour);
                ring.setAlpha(60);
                c.drawCircle(cx, cy, radius, ring);
                ring.setAlpha(255);
                c.drawArc(box, phase, 100f, false, ring);
                break;
            }
            case FILL: {
                box.set(cx - radius, cy - radius, cx + radius, cy + radius);
                ring.setColor(colour);
                c.drawArc(box, -90f, 360f, false, ring);
                break;
            }
            case PULSE: {
                float r = radius * Orb.pulseScale(level);
                paint.setShader(gradient(cx, cy, r, colour));
                c.drawCircle(cx, cy, r, paint);
                paint.setShader(null);
                break;
            }
            case BLOB: {
                blob.reset();
                int steps = 72;
                for (int i = 0; i <= steps; i++) {
                    double t = (Math.PI * 2 * i) / steps;
                    float wobble = reduced ? 0f : (float) (1f + 0.06f * Math.sin(3 * t + phase)
                            + 0.03f * Math.sin(5 * t - phase));
                    float x = cx + (float) Math.cos(t) * radius * wobble;
                    float y = cy + (float) Math.sin(t) * radius * wobble;
                    if (i == 0) blob.moveTo(x, y);
                    else blob.lineTo(x, y);
                }
                blob.close();
                paint.setShader(gradient(cx, cy, radius, colour));
                c.drawPath(blob, paint);
                paint.setShader(null);
                break;
            }
            case PILLS: {
                float barW = radius / 4f;
                float gap = barW / 1.6f;
                float total = 4 * barW + 3 * gap;
                float left = cx - total / 2f;
                paint.setColor(colour);
                for (int i = 0; i < 4; i++) {
                    float barH = radius * Orb.barHeight(level, i);
                    float l = left + i * (barW + gap);
                    box.set(l, cy - barH / 2f, l + barW, cy + barH / 2f);
                    c.drawRoundRect(box, barW / 2f, barW / 2f, paint);
                }
                break;
            }
            case STILL_WARN:
            case STILL_DIM:
            case DIM: {
                paint.setColor(colour);
                paint.setAlpha(look.shape == Orb.Shape.DIM ? 90 : 255);
                c.drawCircle(cx, cy, radius, paint);
                paint.setAlpha(255);
                break;
            }
            case OUTLINE_DANGER: {
                ring.setColor(colour);
                c.drawCircle(cx, cy, radius, ring);
                break;
            }
            default:
                break;
        }
    }

    private Shader gradient(float cx, float cy, float r, int colour) {
        // The lighter end of the gradient is the token, lifted: built from the token's channels so no
        // colour is written down here.
        int lr = Math.min(255, Color.red(colour) + 60);
        int lg = Math.min(255, Color.green(colour) + 60);
        int lb = Math.min(255, Color.blue(colour) + 60);
        int light = (255 << 24) | (lr << 16) | (lg << 8) | lb;
        return new LinearGradient(cx - r, cy - r, cx + r, cy + r, light, colour, Shader.TileMode.CLAMP);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
