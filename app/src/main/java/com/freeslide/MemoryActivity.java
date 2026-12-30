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
            TextView t = new TextView(this);
            t.setText("Nothing saved yet.\n\nWhen a task finishes and the screen shows it worked, its steps are kept here. "
                    + "If he corrects it while it runs, the correction is kept as a lesson.");
            t.setTextColor(getColor(R.color.dim));
            t.setTextSize(13f);
            int p = dp(6);
            t.setPadding(p, p, p, p);
            list.addView(t);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM, HH:mm", Locale.US);
        for (final Lessons.Lesson l : all) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_bubble);
            int p = dp(12);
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
            text.setPadding(0, dp(4), 0, 0);

            TextView meta = new TextView(this);
            meta.setText(f.format(new Date(l.at)) + (l.uses > 0 ? "  ·  used " + l.uses + " times" : ""));
            meta.setTextColor(getColor(R.color.dim));
            meta.setTextSize(10f);
            meta.setPadding(0, dp(6), 0, 0);

            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setPadding(0, dp(6), 0, 0);
            Button edit = new Button(this);
            edit.setText("Edit");
            edit.setTextSize(12f);
            edit.setOnClickListener(v -> edit(l));
            Button del = new Button(this);
            del.setText("Delete");
            del.setTextSize(12f);
            del.setTextColor(getColor(R.color.bad));
            del.setOnClickListener(v -> confirmDelete(l));
            buttons.addView(edit);
            buttons.addView(del);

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
