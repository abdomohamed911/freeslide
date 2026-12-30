package com.freeslide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * The four level bars under the orb: the same number the orb uses, drawn small in the bottom row.
 *
 * It draws nothing it was not told: the level comes in from the audio path that already exists.
 */
public final class LevelBars extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float level = 0f;

    public LevelBars(Context c) {
        super(c);
        paint.setColor(getContext().getColor(R.color.text_dim));
        setContentDescription("Level");
    }

    public void setLevel(float l) {
        level = Orb.level(l);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth();
        float h = getHeight();
        float barW = Math.max(2f, w / 10f);
        float gap = barW;
        float total = 4 * barW + 3 * gap;
        float left = (w - total) / 2f;
        for (int i = 0; i < 4; i++) {
            float barH = h * Orb.barHeight(level, i);
            float l = left + i * (barW + gap);
            box.set(l, (h - barH) / 2f, l + barW, (h + barH) / 2f);
            c.drawRoundRect(box, barW / 2f, barW / 2f, paint);
        }
    }
}
