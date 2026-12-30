package com.freeslide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * The vertical three-stop speed slider: the thumb stretches while it is dragged, snaps to a stop on
 * release with one haptic per stop, and puts everything back if the drag is cancelled.
 *
 * The arithmetic is {@link SpeedSnap}; this only draws it and turns touches into positions. A radio
 * group beside it does the same job for anyone who cannot drag.
 */
public final class SpeedSlider extends View {

    public interface OnStop {
        /** The committed stop, after a release or a choice. */
        void onStop(int index);
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private SpeedSnap snap;
    private OnStop listener;
    private float stretch = 0f;
    private float downY = 0f;

    public SpeedSlider(Context c, SpeedSnap snap, OnStop listener) {
        super(c);
        this.snap = snap;
        this.listener = listener;
        track.setColor(getContext().getColor(R.color.line));
        track.setStrokeWidth(6f);
        track.setStrokeCap(Paint.Cap.ROUND);
        thumb.setColor(getContext().getColor(R.color.accent));
        setContentDescription("Action speed. Drag up or down, or use the choices below");
    }

    public SpeedSnap snap() {
        return snap;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float cx = getWidth() / 2f;
        float top = 24f;
        float bottom = getHeight() - 24f;
        c.drawLine(cx, top, cx, bottom, track);
        int stops = SpeedSnap.STOPS.length;
        float y = top + (bottom - top) * (snap.previewIndex() / (float) (stops - 1));
        float r = 22f + stretch;
        box.set(cx - r, y - r * 1.25f, cx + r, y + r * 1.25f);
        c.drawRoundRect(box, r, r, thumb);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float top = 24f;
        float bottom = getHeight() - 24f;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                snap.startDrag();
                downY = e.getY();
                stretch = 0f;
                position(e.getY(), top, bottom);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                // The thumb stretches with how far the finger has travelled, up to a third of its size.
                float travelled = Math.abs(e.getY() - downY);
                stretch = Math.min(14f, travelled / 8f);
                position(e.getY(), top, bottom);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                stretch = 0f;
                position(e.getY(), top, bottom);
                int committed = snap.release();
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (listener != null) listener.onStop(committed);
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                stretch = 0f;
                snap.cancel();
                invalidate();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private void position(float y, float top, float bottom) {
        float p = (y - top) / Math.max(1f, bottom - top);
        if (p < 0f) p = 0f;
        if (p > 1f) p = 1f;
        if (snap.drag(p)) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
}
