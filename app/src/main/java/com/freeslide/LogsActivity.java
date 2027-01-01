package com.freeslide;

import android.app.Activity;
import android.os.Bundle;
import android.text.TextUtils;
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

    /** Which page of the log is on screen, counted from the newest line. 0 is the last page. */
    private int page = 0;
    private static final int PAGE_LINES = 30;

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
        findViewById(R.id.copyLog).setOnClickListener(v -> {
            // The whole run, not the part that happens to be on screen: a log nobody can read in full is
            // not a log. The count is said out loud so a truncated paste can be told from a short run.
            StringBuilder all = new StringBuilder();
            for (String s : Journal.tail(400)) all.append(s).append('\n');
            copy(all.toString().trim(), "the log, " + all.length() + " characters");
        });
        findViewById(R.id.copyRuns).setOnClickListener(v -> copy(runsText(), "the runs"));
        // A file, not a clipboard: the copy cannot be read back on a test device, and a log nobody can read in
        // full cannot prove anything about a run.
        findViewById(R.id.olderLog).setOnClickListener(v -> {
            if (page + 1 < Journal.pages(PAGE_LINES)) {
                page++;
                render();
            }
        });
        findViewById(R.id.newerLog).setOnClickListener(v -> {
            if (page > 0) {
                page--;
                render();
            }
        });
        findViewById(R.id.exportLog).setOnClickListener(v -> {
            String path = LogFile.save(this);
            android.widget.Toast.makeText(this,
                    path.isEmpty() ? "The log could not be written." : "Saved to " + path,
                    android.widget.Toast.LENGTH_LONG).show();
        });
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
        // One screenful at a time, with the page number said out loud: on a test device the log cannot be pulled off
        // as a file, so successive screenshots of successive pages are how a long run gets read at all.
        int pages = Journal.pages(PAGE_LINES);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;
        List<String> lines = Journal.page(page, PAGE_LINES);
        StringBuilder sb = new StringBuilder();
        sb.append("page ").append(page + 1).append(" of ").append(pages)
                .append(page == 0 ? "  (newest)" : "  (").append(page == 0 ? "" : (page * PAGE_LINES) + " line(s) newer").append(page == 0 ? "" : ")").append('\n');
        for (String s : lines) sb.append(s).append('\n');
        if (lines.isEmpty()) {
            // An empty mono box looks like a log that failed to load. Say what it is instead.
            log.setText("Nothing yet. A task's steps appear here while it runs.");
            log.setBackground(null);
        } else {
            log.setText(sb.toString().trim());
            log.setBackgroundResource(R.drawable.bg_row);
        }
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
        int gap = (int) (6 * getResources().getDisplayMetrics().density);
        if (arr.length() == 0) {
            TextView t = new TextView(this);
            t.setText("No runs yet. Each finished task is kept here with what it did and how long it took.");
            t.setTextColor(getColor(R.color.dim));
            t.setTextSize(12f);
            t.setBackgroundResource(R.drawable.bg_row);
            int p = (int) (12 * getResources().getDisplayMetrics().density);
            t.setPadding(p, p, p, p);
            runs.addView(t);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM, HH:mm", Locale.US);
        int p = (int) (12 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < arr.length() && i < 20; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.bg_row);
            row.setPadding(p, p, p, p);

            TextView goal = new TextView(this);
            goal.setText(o.optString("goal"));
            goal.setTextColor(getColor(R.color.text));
            goal.setTextSize(13f);
            goal.setSingleLine(true);
            goal.setEllipsize(TextUtils.TruncateAt.END);

            TextView outcome = new TextView(this);
            String out = o.optString("outcome");
            outcome.setText(out.isEmpty() ? "no outcome recorded" : out);
            outcome.setTextColor(getColor(R.color.dim));
            outcome.setTextSize(12f);
            outcome.setPadding(0, gap / 2, 0, 0);

            TextView meta = new TextView(this);
            meta.setText(o.optInt("steps") + " steps  \u00b7  " + o.optLong("seconds") + "s  \u00b7  "
                    + f.format(new Date(o.optLong("at", System.currentTimeMillis()))));
            meta.setTextColor(getColor(R.color.dim));
            meta.setTextSize(10f);
            meta.setPadding(0, gap, 0, 0);

            row.addView(goal);
            row.addView(outcome);
            row.addView(meta);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = gap;
            runs.addView(row, lp);
        }
    }

    /** The same lines the recent-runs card shows, as plain text to copy. */
    private String runsText() {
        JSONArray arr = Prefs.runs();
        if (arr.length() == 0) return "";
        SimpleDateFormat f = new SimpleDateFormat("d MMM, HH:mm", Locale.US);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length() && i < 20; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(o.optString("goal")).append("\n")
                    .append(o.optString("outcome")).append("  \u00b7  ")
                    .append(o.optInt("steps")).append(" steps  \u00b7  ")
                    .append(o.optLong("seconds")).append("s  \u00b7  ")
                    .append(f.format(new Date(o.optLong("at", System.currentTimeMillis()))));
        }
        return sb.toString();
    }
}
