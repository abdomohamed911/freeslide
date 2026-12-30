package com.freeslide;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Recap: the last twenty runs, the chats and the lessons this phone actually holds, shown as round
 * cards that flip in, a row of real suggested actions, and one real fact under the mist.
 *
 * Nothing here is invented. A number that does not exist is not shown, and with no history at all the
 * screen says so and shows no cards.
 */
public final class RecapActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        setContentView(build());
        Insets.apply(findViewById(android.R.id.content));
    }

    private View build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.bg));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Recap");
        title.setTextSize(28f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.text));
        root.addView(title);

        // What the phone really stores: the last twenty runs.
        List<String> outcomes = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        List<String> goals = new ArrayList<>();
        JSONArray runs = Prefs.runs();
        for (int i = 0; i < runs.length(); i++) {
            try {
                JSONObject o = runs.getJSONObject(i);
                String outcome = o.optString("outcome", "");
                outcomes.add(outcome);
                times.add(o.optLong("at", 0));
                String goal = o.optString("goal", "");
                if (!goal.isEmpty()) goals.add(goal);
            } catch (Throwable ignored) {
            }
        }
        int done = Recap.countOutcome(outcomes, "done");
        int stopped = Recap.countOutcome(outcomes, "stopped");
        int failed = Recap.countOutcome(outcomes, "failed");
        int days = Recap.distinctDays(times);
        int lessons = Lessons.all().size();

        List<Recap.Card> cards = Recap.cards(outcomes.size(), done, stopped, failed, days, lessons);
        if (cards.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Nothing to recap yet. Run a task and it will show up here.");
            empty.setTextColor(getColor(R.color.text_dim));
            empty.setTextSize(15f);
            empty.setPadding(0, dp(24), 0, 0);
            root.addView(empty);
            scroll.addView(root);
            return scroll;
        }

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(0, dp(20), 0, 0);
        LinearLayout row = null;
        for (int i = 0; i < cards.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row);
            }
            row.addView(cardView(cards.get(i), i));
        }
        root.addView(grid);

        // The fact under the mist, with the button that reveals it in one step.
        ScribbleReveal mist = new ScribbleReveal(this);
        mist.setFact(Recap.fact(outcomes.size(), days));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(180));
        mp.topMargin = dp(24);
        mist.setLayoutParams(mp);
        root.addView(mist);
        Button reveal = new Button(this);
        reveal.setText("Reveal");
        reveal.setContentDescription("Reveal the message under the mist");
        reveal.setOnClickListener(v -> {
            mist.reveal();
            mist.announceForAccessibility(Recap.fact(outcomes.size(), days));
        });
        root.addView(reveal);

        // Suggested actions from goals he really typed, newest first. Tapping fills the chat, never runs.
        List<String> suggested = Suggestions.from(goals, "");
        if (!suggested.isEmpty()) {
            TextView h = new TextView(this);
            h.setText("Try one again");
            h.setTextSize(17f);
            h.setTextColor(getColor(R.color.text));
            h.setPadding(0, dp(24), 0, dp(8));
            root.addView(h);
            HorizontalScrollView hs = new HorizontalScrollView(this);
            LinearLayout cardsRow = new LinearLayout(this);
            cardsRow.setOrientation(LinearLayout.HORIZONTAL);
            for (final String s : suggested) {
                TextView c = new TextView(this);
                c.setText(s);
                c.setTextSize(15f);
                c.setTextColor(getColor(R.color.text));
                c.setBackgroundResource(R.drawable.bg_card);
                int cp = dp(14);
                c.setPadding(cp, cp, cp, cp);
                c.setMaxWidth(dp(220));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = dp(10);
                c.setLayoutParams(lp);
                c.setContentDescription("Suggestion: " + s);
                c.setOnClickListener(v -> {
                    // It fills the chat's input and stops there: running it is his decision.
                    setResult(RESULT_OK, new android.content.Intent().putExtra("suggestion", s));
                    finish();
                });
                // The card carries its own button, as the reference's cards do.
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundResource(R.drawable.bg_card);
                int cp2 = dp(14);
                card.setPadding(cp2, cp2, cp2, cp2);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(10);
                card.setLayoutParams(clp);
                card.addView(c);
                Button use = button("Start chatting", R.color.accent);
                use.setContentDescription("Put this goal in the chat");
                use.setOnClickListener(v -> {
                    setResult(RESULT_OK, new android.content.Intent().putExtra("suggestion", s));
                    finish();
                });
                card.addView(use);
                cardsRow.addView(card);
            }
            hs.addView(cardsRow);
            root.addView(hs);
        }

        // Sharing: the label changes to Exporting… and a real progress bar follows the real work, which
        // is building the text, scrubbing it and handing it to the system sheet. Nothing is shared until
        // the scrub has passed.
        final android.widget.ProgressBar progress = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(3);
        progress.setProgress(0);
        progress.setVisibility(View.GONE);
        root.addView(progress);

        final Button shareRecap = button("Share recap", R.color.surface_2);
        shareRecap.setContentDescription("Share the recap counts");
        final Button shareLog = button("Share log", R.color.surface_2);
        shareLog.setContentDescription("Share the log with sensitive values removed");
        final int r = outcomes.size(), d = done, st = stopped, f = failed, dy = days, le = lessons;
        shareRecap.setOnClickListener(v -> export(shareRecap, progress, () -> {
            String text = Export.recap(Version.NAME, r, d, st, f, dy, le);
            Export.check(text, goals);
            return text;
        }));
        shareLog.setOnClickListener(v -> export(shareLog, progress, () -> {
            java.util.List<String> lines = new java.util.ArrayList<>();
            for (int i = 0; i < runs.length(); i++) {
                try {
                    JSONObject o = runs.getJSONObject(i);
                    lines.add("run: " + o.optString("outcome", "") + " in " + o.optInt("steps", 0)
                            + " steps, " + o.optLong("seconds", 0) + "s");
                } catch (Throwable ignored) {
                }
            }
            String text = Export.log(lines, 40);
            Export.check(text, goals);
            return text;
        }));
        root.addView(shareRecap);
        root.addView(shareLog);

        Button back = new Button(this);
        back.setText("Back to chat");
        back.setContentDescription("Close the recap");
        back.setOnClickListener(v -> finish());
        back.setPadding(0, dp(24), 0, 0);
        root.addView(back);

        scroll.addView(root);
        return scroll;
    }

    /** One share: the label changes, the bar follows the real steps, and only a scrubbed text is shared. */
    private void export(final Button button, final android.widget.ProgressBar progress, final Build build) {
        final String was = button.getText().toString();
        button.setEnabled(false);
        button.setText("Exporting…");
        progress.setVisibility(View.VISIBLE);
        progress.setProgress(1);
        new Thread(() -> {
            String text = null;
            String problem = null;
            try {
                text = build.text();
                runOnUiThread(() -> progress.setProgress(2));
            } catch (Export.NotShareable e) {
                problem = e.what;
            } catch (Throwable t) {
                problem = Crash.firstLine(t);
            }
            final String out = text;
            final String bad = problem;
            runOnUiThread(() -> {
                progress.setProgress(3);
                progress.setVisibility(View.GONE);
                button.setEnabled(true);
                button.setText(was);
                if (out == null) {
                    android.widget.Toast.makeText(this, "Not shared: " + bad,
                            android.widget.Toast.LENGTH_LONG).show();
                    Journal.line("export: refused, " + bad);
                    return;
                }
                android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(android.content.Intent.EXTRA_TEXT, out);
                startActivity(android.content.Intent.createChooser(send, "Share"));
                Journal.line("export: shared " + out.length() + " characters, scrubbed");
            });
        }, "recap-export").start();
    }

    /** What a share builds. */
    private interface Build {
        String text() throws Export.NotShareable;
    }

    private View cardView(Recap.Card card, int index) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(110), 1f);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        box.setLayoutParams(lp);

        TextView value = new TextView(this);
        value.setText(card.value);
        value.setTextSize(28f);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setTextColor(getColor(R.color.text));
        value.setGravity(Gravity.CENTER);

        TextView label = new TextView(this);
        label.setText(card.label);
        label.setTextSize(13f);
        label.setTextColor(getColor(R.color.text_dim));
        label.setGravity(Gravity.CENTER);

        box.addView(value);
        box.addView(label);
        box.setContentDescription(card.value + " " + card.label);

        // The flip: a card turns into place, staggered, and under reduced motion it simply appears.
        if (!Motion.reduced(animatorScale())) {
            box.setRotationY(90f);
            box.setAlpha(0f);
            box.animate().rotationY(0f).alpha(1f).setStartDelay(index * 60L)
                    .setDuration(Motion.MOVE).start();
        }
        return box;
    }

    private float animatorScale() {
        try {
            return android.provider.Settings.Global.getFloat(getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Throwable t) {
            return 1f;
        }
    }

    private Button button(String text, int colorRes) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(15f);
        b.setTextColor(getColor(R.color.on_accent));
        b.setBackgroundColor(getColor(colorRes));
        b.setMinimumHeight(dp(48));
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
