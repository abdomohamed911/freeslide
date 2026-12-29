package com.freeslide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/**
 * The dot that shows where the next touch is going.
 *
 * From My Dive (dreamstation1/mydive, Apache 2.0), rewritten here: their arrow is drawn through a
 * non-interactive overlay so the owner can see what the app is about to do before it does it. Ours is a
 * ring rather than an arrow, and it is on screen for a moment at the point that is about to be pressed.
 * It never takes a touch itself: touches go through it to whatever is underneath.
 */
final class Pointer extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float unit = getResources().getDisplayMetrics().density;

    Pointer(Context c) {
        super(c);
        fill.setColor(0xFFF97316);
        fill.setStyle(Paint.Style.FILL);
        ring.setColor(Color.WHITE);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2f * unit);
        setAlpha(0.9f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(cx, cy) - 3f * unit;
        canvas.drawCircle(cx, cy, r, fill);
        canvas.drawCircle(cx, cy, r, ring);
    }
}
