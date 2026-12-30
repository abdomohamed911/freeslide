package com.freeslide;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The voice picker: the orb, the name, the one line Google gives it, dots, previous and next, and a
 * button that saves the page.
 *
 * Dragging previews a page. Releasing past 40% of the width, or with a fling, commits it; anything else
 * restores the page the drag started on, and a commit is the only thing that is ever saved. Every name
 * comes from {@link Voices}, which holds only the thirty Google documents, so nothing else can be sent.
 */
public final class VoicePickerActivity extends Activity {

    private OrbView orb;
    private TextView name;
    private TextView description;
    private TextView dots;
    private LinearLayout root;
    private int committed;
    private int previewed;
    private float downX;
    private float downY;
    private long downAt;
    private int width;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        committed = Voices.indexOf(Prefs.liveVoice());
        previewed = committed;
        setContentView(build());
        Insets.apply(findViewById(android.R.id.content));
        render();
    }

    private View build() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(getColor(R.color.bg));
        int pad = dp(24);
        root.setPadding(pad, pad, pad, pad);

        Button cancelTop = button("Cancel", R.color.surface_2);
        cancelTop.setContentDescription("Cancel without changing the voice");
        cancelTop.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.START;
        cancelTop.setLayoutParams(clp);
        root.addView(cancelTop);

        TextView title = new TextView(this);
        title.setText("Choose a voice");
        title.setTextSize(22f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.text));
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        orb = new OrbView(this);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220));
        orb.setLayoutParams(op);
        orb.setContentDescription("Voice preview. Swipe left or right to change the voice");
        // The resting shape is the four pills, as the reference's picker shows them.
        orb.setLook(Orb.speaking(true));
        orb.setLevel(0.6f);
        root.addView(orb);

        name = new TextView(this);
        name.setTextSize(17f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(getColor(R.color.text));
        name.setGravity(Gravity.CENTER);
        root.addView(name);

        description = new TextView(this);
        description.setTextSize(15f);
        // One line under the name, from the documentation, as the reference has it.
        description.setTextColor(getColor(R.color.text_dim));
        description.setGravity(Gravity.CENTER);
        description.setPadding(0, dp(8), 0, dp(8));
        root.addView(description);

        dots = new TextView(this);
        dots.setTextSize(17f);
        dots.setTextColor(getColor(R.color.accent));
        dots.setGravity(Gravity.CENTER);
        dots.setContentDescription("Page");
        root.addView(dots);

        // The gesture, with the button alternative beside it for anyone who cannot swipe.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dp(16), 0, dp(16));
        Button prev = button("Previous", R.color.surface_2);
        prev.setContentDescription("Previous voice");
        prev.setOnClickListener(v -> step(-1));
        Button next = button("Next", R.color.surface_2);
        next.setContentDescription("Next voice");
        next.setOnClickListener(v -> step(1));
        row.addView(prev);
        row.addView(next);
        root.addView(row);

        Button save = button("Set as default", R.color.accent);
        save.setContentDescription("Save this voice");
        save.setOnClickListener(v -> {
            committed = previewed;
            Prefs.setLiveVoice(Voices.name(committed));
            Journal.line("voice: the owner chose " + Voices.name(committed));
            finish();
        });
        root.addView(save);

        Button cancel = button("Cancel", R.color.surface_2);
        cancel.setContentDescription("Cancel without changing the voice");
        cancel.setOnClickListener(v -> finish());
        root.addView(cancel);

        orb.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    downY = e.getY();
                    downAt = System.currentTimeMillis();
                    width = v.getWidth();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    previewed = Voices.preview(committed, e.getX() - downX, width);
                    render();
                    return true;
                case MotionEvent.ACTION_UP: {
                    float drag = e.getX() - downX;
                    long ms = Math.max(1, System.currentTimeMillis() - downAt);
                    float velocity = (drag / ms) * 1000f;
                    previewed = Voices.released(committed, previewed, drag, velocity, width);
                    // Nothing is saved here: the button is the commit, and a drag that ends short
                    // leaves the page it started on.
                    render();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    previewed = committed;
                    render();
                    return true;
                default:
                    return false;
            }
        });
        return root;
    }

    private void step(int by) {
        previewed = Math.max(0, Math.min(Voices.count() - 1, previewed + by));
        render();
    }

    private void render() {
        name.setText(Voices.name(previewed));
        description.setText(Voices.description(previewed));
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < Voices.count(); i++) d.append(i == previewed ? "●" : "○");
        dots.setText(d.toString());
        dots.setContentDescription("Voice " + (previewed + 1) + " of " + Voices.count());
        orb.setContentDescription(Voices.name(previewed) + ", " + Voices.description(previewed)
                + ". Swipe left or right to change the voice");
    }

    private Button button(String text, int colorRes) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(15f);
        b.setTextColor(getColor(R.color.on_accent));
        b.setBackgroundColor(getColor(colorRes));
        b.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
