package com.freeslide;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Four short slides before the real setup: what this is, that it reads the screen, that you watch it and
 * can stop it, and what it asks before it acts. The permission and key steps are not touched: they come
 * after this, exactly as they were.
 *
 * It is shown once. Skipping it counts as seeing it, because the real setup still explains each step, and
 * the privacy notice inside that setup is the one that cannot be skipped.
 */
public final class OnboardingActivity extends Activity {

    /** The slides, in order. The words say what the app does, not what it might do. */
    private static final String[][] SLIDES = {
            {"You talk to it", "Say what you want done on this phone. It works by writing commands, one at a time, and you see each one."},
            {"It reads your screen", "It sees what is on the screen to know what to press: the elements, their labels and where they are."},
            {"You watch, and you can stop", "A cursor shows where it is about to touch. Stop is always there, and it stops at the next step."},
            {"It asks before it acts", "Anything that sends, pays, books, calls or deletes asks you first. Your keys stay on the phone."},
    };

    private int index = 0;
    private TextView title, body, progress;
    private android.widget.ProgressBar bar;
    private Button back, next, skip;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        if (Prefs.onboardingSeen()) {
            finish();
            return;
        }
        setContentView(build());
        Insets.apply(findViewById(android.R.id.content));
        show();
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        int pad = dp(24);
        root.setPadding(pad, dp(48), pad, pad);

        // The orb, gently floating, and still under reduced motion.
        OrbView orb = new OrbView(this);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(dp(96), dp(96));
        op.gravity = Gravity.CENTER_HORIZONTAL;
        orb.setLayoutParams(op);
        orb.setLook(Orb.look("READY"));
        orb.setContentDescription("Freeslide");
        if (!Motion.reduced(MainActivity.animatorScaleOf(this))) {
            orb.setTranslationY(0f);
            orb.animate().translationY(dp(6)).setDuration(2400).setStartDelay(200).start();
        }
        root.addView(orb);

        title = new TextView(this);
        title.setTextSize(28f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.text));
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(24), 0, dp(12));
        root.addView(title);

        body = new TextView(this);
        body.setTextSize(17f);
        body.setTextColor(getColor(R.color.text_dim));
        body.setGravity(Gravity.CENTER);
        root.addView(body);

        bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(SLIDES.length);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        bp.topMargin = dp(20);
        bar.setLayoutParams(bp);
        bar.setContentDescription("Introduction progress");
        root.addView(bar);

        progress = new TextView(this);
        progress.setTextSize(13f);
        progress.setTextColor(getColor(R.color.text_dim));
        progress.setGravity(Gravity.CENTER);
        progress.setPadding(0, dp(24), 0, dp(8));
        root.addView(progress);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        back = button("Back", R.color.surface_2);
        back.setContentDescription("Previous slide");
        back.setOnClickListener(v -> {
            if (index > 0) {
                index--;
                show();
            }
        });
        next = button("Next", R.color.accent);
        next.setOnClickListener(v -> {
            if (index < SLIDES.length - 1) {
                index++;
                show();
            } else {
                done();
            }
        });
        row.addView(back);
        row.addView(next);
        root.addView(row);

        skip = button("Skip", R.color.surface_2);
        skip.setContentDescription("Skip the introduction");
        skip.setOnClickListener(v -> done());
        root.addView(skip);

        return root;
    }

    private void show() {
        String[] s = SLIDES[index];
        title.setText(s[0]);
        body.setText(s[1]);
        progress.setText((index + 1) + " of " + SLIDES.length);
        if (bar != null) bar.setProgress(index + 1);
        back.setEnabled(index > 0);
        next.setText(index == SLIDES.length - 1 ? "Continue" : "Next");
        next.setContentDescription(index == SLIDES.length - 1
                ? "Continue to setup" : "Next slide");
        // Nothing is announced on arrival; the screen reader reads the slide it lands on.
        title.announceForAccessibility(s[0] + ". " + s[1]);
    }

    private void done() {
        Prefs.setOnboardingSeen(true);
        Journal.line("onboarding: seen, so it is not shown again");
        finish();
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
