package com.freeslide;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The lessons he can see, change and remove. */
public class MemoryActivity extends Activity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        Lessons.init(this);
        setContentView(R.layout.activity_memory);
        Insets.apply(findViewById(R.id.root));
        MainActivity.applyInsets(findViewById(R.id.root));
        list = findViewById(R.id.list);
        findViewById(R.id.back).setOnClickListener(v -> finish());
        render();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void render() {
        list.removeAllViews();
        List<Lessons.Lesson> all = Lessons.all();
        if (all.isEmpty()) {
            // The empty state is a card like the ones the lessons will be, so the screen does not look
            // broken while there is nothing to show.
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            int p = dp(16);
            card.setPadding(p, p, p, p);

            TextView head = new TextView(this);
            head.setText("Nothing saved yet");
            head.setTextColor(getColor(R.color.text));
            head.setTextSize(15f);

            TextView body = new TextView(this);
            body.setText("When a task finishes and the screen shows it worked, its steps are kept here. "
                    + "If he corrects it while it runs, the correction is kept as a lesson.");
            body.setTextColor(getColor(R.color.dim));
            body.setTextSize(13f);
            body.setLineSpacing(dp(2), 1f);
            body.setPadding(0, dp(8), 0, 0);

            card.addView(head);
            card.addView(body);
            list.addView(card);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM, HH:mm", Locale.US);
        for (final Lessons.Lesson l : all) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            int p = dp(14);
            card.setPadding(p, p, p, p);

            TextView task = new TextView(this);
            task.setText(l.task);
            task.setTextColor(getColor(R.color.dim));
            task.setTextSize(11f);
            task.setSingleLine(true);
            task.setEllipsize(android.text.TextUtils.TruncateAt.END);

            TextView text = new TextView(this);
            text.setText(l.text);
            text.setTextColor(getColor(R.color.text));
            text.setTextSize(14f);
            text.setLineSpacing(dp(2), 1f);
            text.setPadding(0, dp(6), 0, 0);

            TextView meta = new TextView(this);
            meta.setText(f.format(new Date(l.at)) + (l.uses > 0 ? "  ·  used " + l.uses + " times" : ""));
            meta.setTextColor(getColor(R.color.dim));
            meta.setTextSize(10f);
            meta.setPadding(0, dp(6), 0, 0);

            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(android.view.Gravity.END);
            buttons.setPadding(0, dp(10), 0, 0);
            Button edit = new Button(this, null, 0, R.style.Chip);
            edit.setText("Edit");
            edit.setContentDescription("Edit this lesson");
            edit.setOnClickListener(v -> edit(l));
            Button del = new Button(this, null, 0, R.style.Chip);
            del.setText("Delete");
            del.setContentDescription("Delete this lesson");
            del.setTextColor(getColor(R.color.bad));
            del.setOnClickListener(v -> confirmDelete(l));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(6);
            buttons.addView(edit, blp);
            buttons.addView(del, blp);

            card.addView(task);
            card.addView(text);
            card.addView(meta);
            card.addView(buttons);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            list.addView(card, lp);
        }
    }

    private void edit(final Lessons.Lesson l) {
        final EditText box = new EditText(this);
        box.setText(l.text);
        box.setTextColor(getColor(R.color.text));
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.setMinLines(2);
        new AlertDialog.Builder(this)
                .setTitle("Edit lesson")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    Lessons.update(l.id, box.getText().toString());
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDelete(final Lessons.Lesson l) {
        new AlertDialog.Builder(this)
                .setTitle("Delete this lesson?")
                .setMessage(l.text)
                .setPositiveButton("Delete", (d, w) -> {
                    Lessons.remove(l.id);
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
