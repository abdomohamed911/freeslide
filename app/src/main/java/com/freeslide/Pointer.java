package com.freeslide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * The cursor that shows where the next touch is going: an arrow whose tip sits exactly on the point
 * that is about to be pressed. The words that go with it are the bar's step line, not a label here.
 *
 * From My Dive (dreamstation1/mydive, Apache 2.0), rewritten here: their arrow is drawn through a
 * non-interactive overlay so the owner can see what the app is about to do before it does it. The look
 * is the owner's: a cursor arrow in the bar's own accent, drawn with Android graphics. It never takes a
 * touch itself.
 */
final class Pointer extends View {

    /** The owner's arrow: viewBox 0 0 20 20, the tip at the top left. */
    private static final Path ARROW = new Path();

    static {
        // The arcs in the original path have a radius under one unit, so they are corners here: at
        // 26 dp they are the same shape and there is no arc maths to get wrong.
        ARROW.moveTo(19.438f, 6.716f);
        ARROW.lineTo(1.115f, 0.05f);
        ARROW.lineTo(0.05f, 1.116f);
        ARROW.lineTo(6.712f, 19.45f);
        ARROW.lineTo(8.269f, 19.475f);
        ARROW.lineTo(11.467f, 11.475f);
        ARROW.lineTo(19.462f, 8.275f);
        ARROW.lineTo(19.462f, 6.716f);
        ARROW.close();
    }

    private final float unit = getResources().getDisplayMetrics().density;
    private final float arrowScale = 26f * unit / 20f;   // 20 units of path become 26 dp
    private final float inset = 3f * unit;

    private final Paint arrowFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowEdge = new Paint(Paint.ANTI_ALIAS_FLAG);

    Pointer(Context c) {
        super(c);
        arrowFill.setStyle(Paint.Style.FILL);
        arrowFill.setColor(c.getColor(R.color.accent));
        arrowEdge.setStyle(Paint.Style.STROKE);
        arrowEdge.setStrokeWidth(1.4f * unit);
        // A dark edge so the arrow reads on a white screen as well as a dark one.
        // A dark edge so the arrow reads on a white screen as well as a dark one: the background token
        // with an alpha, never a colour of its own.
        arrowEdge.setColor((c.getColor(R.color.bg) & ((1 << 24) - 1)) | (0x66 << 24));
        setAlpha(0.96f);
    }

    /** Where the arrow tip sits inside this view, in pixels: the caller places the view from this. */
    float tipX() {
        return inset;
    }

    float tipY() {
        return inset;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.translate(tipX(), tipY());
        canvas.scale(arrowScale, arrowScale);
        canvas.drawPath(ARROW, arrowFill);
        canvas.drawPath(ARROW, arrowEdge);
        canvas.restore();
    }
}
