package com.freeslide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * The mist, and what it hides.
 *
 * A card covered in mist that clears where a finger passes over it. The Reveal button does the same
 * thing in one step for anyone who cannot scribble, so the fact is never behind a gesture alone.
 */
public final class ScribbleReveal extends View {

    private final Paint mist = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eraser = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private String fact = "";
    private boolean revealed = false;
    private float lastX = -1f;
    private float lastY = -1f;

    public ScribbleReveal(Context c) {
        super(c);
        mist.setColor(getContext().getColor(R.color.surface_2));
        text.setColor(getContext().getColor(R.color.text));
        text.setTextSize(46f);
        text.setTextAlign(Paint.Align.CENTER);
        eraser.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        eraser.setStyle(Paint.Style.STROKE);
        eraser.setStrokeWidth(70f);
        eraser.setStrokeCap(Paint.Cap.ROUND);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setContentDescription("A covered message. Reveal it with the button or by rubbing");
    }

    public void setFact(String f) {
        fact = f == null ? "" : f;
        invalidate();
    }

    /** The button alternative: the whole card clears at once. */
    public void reveal() {
        revealed = true;
        invalidate();
    }

    public boolean revealed() {
        return revealed;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                lastX = e.getX();
                lastY = e.getY();
                invalidate();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        box.set(0, 0, getWidth(), getHeight());
        if (revealed) {
            // Cleared: the fact, in the theme's text colour.
            drawFact(c);
            return;
        }
        c.drawRoundRect(box, 28f, 28f, mist);
        if (lastX >= 0) {
            // Where the finger has been, the mist is gone.
            c.drawCircle(lastX, lastY, 60f, eraser);
        }
        text.setColor(getContext().getColor(R.color.text_dim));
        text.setTextSize(38f);
        c.drawText("Rub to reveal", getWidth() / 2f, getHeight() / 2f, text);
    }

    private void drawFact(Canvas c) {
        text.setColor(getContext().getColor(R.color.text));
        text.setTextSize(46f);
        float y = getHeight() / 2f;
        for (String line : wrap(fact, 26)) {
            c.drawText(line, getWidth() / 2f, y, text);
            y += 56f;
        }
    }

    private java.util.List<String> wrap(String s, int per) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String[] words = s.split(" ");
        StringBuilder line = new StringBuilder();
        for (String w : words) {
            if (line.length() + w.length() + 1 > per) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(w);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
