package com.freeslide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * The ring that fills as the chat is pulled up, and turns into the filled pencil at the threshold.
 *
 * It draws only what {@link NewChatPull} says: a ring whose sweep is the pull's progress, and once past
 * the threshold a filled circle with a pencil mark. Nothing here decides anything.
 */
public final class PullRing extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float progress = 0f;
    private boolean past = false;

    public PullRing(Context c) {
        super(c);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(6f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(getContext().getColor(R.color.text_dim));
        glyph.setColor(getContext().getColor(R.color.on_accent));
        glyph.setStrokeWidth(6f);
        glyph.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription("Pull up to start a new chat");
    }

    public void set(float progress, boolean past) {
        this.progress = progress;
        this.past = past;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float r = Math.min(getWidth(), getHeight()) / 2f - 6f;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        box.set(cx - r, cy - r, cx + r, cy + r);
        if (past) {
            // Filled, with a pencil: the pull has gone far enough.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(getContext().getColor(R.color.accent));
            c.drawCircle(cx, cy, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            c.drawLine(cx - r * 0.35f, cy + r * 0.35f, cx + r * 0.35f, cy - r * 0.35f, glyph);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(getContext().getColor(R.color.text_dim));
            c.drawCircle(cx, cy, r, paint);
            paint.setColor(getContext().getColor(R.color.accent));
            c.drawArc(box, -90f, 360f * progress, false, paint);
        }
    }
}
