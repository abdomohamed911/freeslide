package com.freeslide;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Everything the run did, on its own screen. Opened from the drawer. */
public class LogsActivity extends Activity {

    private TextView status, plan, log, modelChip, promptView;
    private LinearLayout runs;
    private final Runnable refresh = this::render;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        Chats.init(this);
        setContentView(R.layout.activity_logs);
        Insets.apply(findViewById(R.id.root));
        MainActivity.applyInsets(findViewById(R.id.root));
        status = findViewById(R.id.status);
        plan = findViewById(R.id.plan);
        log = findViewById(R.id.log);
        modelChip = findViewById(R.id.modelChip);
        runs = findViewById(R.id.runs);
        promptView = findViewById(R.id.promptView);
        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.copyReply).setOnClickListener(v -> copy(Journal.lastReply, "the last reply"));
        findViewById(R.id.copyPrompt).setOnClickListener(v -> copy(Journal.systemPrompt, "the instructions"));
        findViewById(R.id.copyLog).setOnClickListener(v -> copy(log.getText().toString(), "the log"));
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Journal.addListener(refresh);
        render();
    }

    @Override
    protected void onPause() {
        Journal.removeListener(refresh);
        super.onPause();
    }

    private void render() {
        status.setText(Journal.status == null || Journal.status.isEmpty() ? "Nothing running." : Journal.status);
        plan.setText(Journal.plan == null ? "" : Journal.plan);
        List<String> lines = Journal.tail(400);
        StringBuilder sb = new StringBuilder();
        for (String s : lines) sb.append(s).append('\n');
        log.setText(lines.isEmpty() ? "Nothing yet." : sb.toString().trim());
        String m = Journal.model;
        if (m == null || m.isEmpty()) m = Prefs.lastGoodModel();
        modelChip.setText(m == null ? "" : m);
        promptView.setText(Journal.systemPrompt == null || Journal.systemPrompt.isEmpty()
                ? "(nothing has run yet in this session)" : Journal.systemPrompt);
        renderRuns();
    }

    private void copy(String text, String what) {
        if (text == null || text.trim().isEmpty()) {
            android.widget.Toast.makeText(this, "There is no " + what + " yet.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Freeslide " + what, text));
        android.widget.Toast.makeText(this, "Copied " + what + ".", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void renderRuns() {
        JSONArray arr = Prefs.runs();
        runs.removeAllViews();
        if (arr.length() == 0) {
            TextView t = new TextView(this);
            t.setText("Nothing yet.");
            t.setTextColor(getColor(R.color.dim));
            t.setTextSize(12f);
            runs.addView(t);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM, HH:mm", Locale.US);
        for (int i = 0; i < arr.length() && i < 20; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            TextView t = new TextView(this);
            String when = f.format(new Date(o.optLong("at", System.currentTimeMillis())));
            t.setText(o.optString("goal") + "\n" + o.optString("outcome") + "  ·  "
                    + o.optInt("steps") + " steps  ·  " + o.optLong("seconds") + "s  ·  " + when);
            t.setTextSize(12f);
            t.setTextColor(getColor(R.color.dim));
            t.setBackgroundResource(R.drawable.bg_row);
            int p = (int) (10 * getResources().getDisplayMetrics().density);
            t.setPadding(p, p, p, p);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = p / 2;
            runs.addView(t, lp);
        }
    }
}
