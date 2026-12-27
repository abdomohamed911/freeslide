package com.freeslide;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_SPEECH = 7;
    private static final int REQ_NOTIFY = 8;

    private EditText goal;
    private Button start, stop, mic, setupBtn, setupRow;
    private TextView status, plan, log, chat, chip, setupWarn, modelChip;
    private LinearLayout runs, setupCard;
    private Switch askRisky;

    private final Runnable refresh = this::render;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean pendingStart = false;
    private boolean notifyAsked = false;
    private boolean awaitingBattery = false;
    private String pendingGoal = "";
    /** The plan the agent proposed, waiting for the owner to say go. */
    private boolean awaitingGo = false;
    private String agreedPlan = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Crash.install(this);
        setContentView(R.layout.activity_main);

        goal = findViewById(R.id.goal);
        start = findViewById(R.id.start);
        stop = findViewById(R.id.stop);
        mic = findViewById(R.id.mic);
        setupBtn = findViewById(R.id.setupBtn);
        setupRow = findViewById(R.id.setupRow);
        status = findViewById(R.id.status);
        plan = findViewById(R.id.plan);
        log = findViewById(R.id.log);
        chat = findViewById(R.id.chat);
        chip = findViewById(R.id.chip);
        modelChip = findViewById(R.id.modelChip);
        setupWarn = findViewById(R.id.setupWarn);
        runs = findViewById(R.id.runs);
        setupCard = findViewById(R.id.setupCard);

        findViewById(R.id.tabChat).setOnClickListener(v -> showTab(true));
        findViewById(R.id.tabLogs).setOnClickListener(v -> showTab(false));
        findViewById(R.id.tabSettings).setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));

        start.setOnClickListener(v -> {
            // While a task runs the same button talks to it instead of starting a second one.
            if (Runner.running || Journal.state == Journal.State.RUNNING || Journal.state == Journal.State.WAITING) {
                String t = goal.getText().toString().trim();
                if (t.isEmpty()) {
                    Toast.makeText(this, "Type what you want to tell it first.", Toast.LENGTH_SHORT).show();
                    return;
                }
                Runner.tell(t);
                goal.setText("");
                Journal.said("You: " + t);
            } else {
                begin();
            }
        });
        stop.setOnClickListener(v -> SessionService.stop(this));
        mic.setOnClickListener(v -> speak());
        View.OnClickListener openSetup = v -> startActivity(new Intent(this, SetupActivity.class));
        setupRow.setOnClickListener(openSetup);
        setupBtn.setOnClickListener(v -> {
            int sc = Setup.state(this);
            if (!Prefs.hasKey()) {
                startActivity(new Intent(this, SetupActivity.class));
            } else if (sc == Setup.REFUSED) {
                Setup.openAppInfo(this);
            } else if (sc == Setup.OFF) {
                Setup.openScreenDetail(this);
            } else if (sc == Setup.STARTING) {
                Crash.clear(this);
                Journal.setState(Journal.State.IDLE, "Checking again...");
                checkScreen(20);
            } else {
                startActivity(new Intent(this, SetupActivity.class));
            }
        });
        askRisky = findViewById(R.id.askRisky);
        askRisky.setChecked(Prefs.askRisky());
        askRisky.setOnCheckedChangeListener((v, on) -> Prefs.setAskRisky(on));

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Journal.addListener(refresh);
        if (pendingStart && awaitingBattery) {
            awaitingBattery = false;
            permissionsThenStart();
            return;
        }
        boolean quiet = Journal.state == Journal.State.IDLE || Journal.state == Journal.State.DONE
                || Journal.state == Journal.State.FAILED || Journal.state == Journal.State.STOPPED;
        if (quiet && Setup.screenOn(this) && !Setup.connected()) {
            Journal.setState(Journal.State.IDLE, Setup.explain(this));
            checkScreen(20);
            return;
        }
        render();
    }

    @Override
    protected void onPause() {
        Journal.removeListener(refresh);
        super.onPause();
    }

    /** Ask what it will do, before it is allowed to touch the screen. */
    private void propose() {
        final String g = goal.getText().toString().trim();
        if (g.isEmpty()) {
            Toast.makeText(this, "Type what you want it to do first.", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingGoal = g;
        awaitingGo = true;
        Journal.said("You: " + g);
        Journal.setState(Journal.State.IDLE, "working out a plan, nothing on screen yet");
        start.setText("Go");
        new Thread(() -> {
            final String plan = Model.plan(g);
            runOnUiThread(() -> {
                agreedPlan = plan;
                Journal.said("Agent: " + (plan.isEmpty()
                        ? "I could not reach the model to make a plan. Press Go to start anyway, or check the key in Settings."
                        : plan));
                Journal.setState(Journal.State.IDLE,
                        plan.isEmpty() ? "no plan, press Go to start anyway" : "say go when you want it to start");
                render();
            });
        }, "plan").start();
    }

    /** Chat is home. Logs is the same journal he had, one tab over. */
    private void showTab(boolean chatTab) {
        findViewById(R.id.chatSection).setVisibility(chatTab ? View.VISIBLE : View.GONE);
        findViewById(R.id.logsSection).setVisibility(chatTab ? View.GONE : View.VISIBLE);
    }

    private void begin() {
        if (Journal.state == Journal.State.PAUSED && Runner.current() != null) {
            SessionService.resume(this);
            return;
        }
        String g = goal.getText().toString().trim();
        if (g.isEmpty()) {
            Toast.makeText(this, "Write what you want it to do first.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Prefs.hasKey()) {
            Toast.makeText(this, "Add an API key below first.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        if (!Setup.screenOn(this)) {
            // Only when it is really off. The setup screen says so in one line.
            Journal.setState(Journal.State.IDLE, "Screen control is off. Turn it on once, then press Start.");
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(goal.getWindowToken(), 0);
        pendingGoal = g;
        permissionsThenStart();
    }

    /** Everything the run needs, taken here, so nothing stops it in the middle. */
    private void permissionsThenStart() {
        if (Build.VERSION.SDK_INT >= 33 && !notifyAsked
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifyAsked = true;
            pendingStart = true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
            return;
        }
        if (!Setup.batteryFree(this) && !Prefs.askedBattery()) {
            Prefs.setAskedBattery(true);
            awaitingBattery = true;
            pendingStart = true;
            Setup.askBattery(this);
            return;
        }
        startWhenReady(24);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] granted) {
        super.onRequestPermissionsResult(code, perms, granted);
        if (code == REQ_NOTIFY && pendingStart) {
            pendingStart = false;
            permissionsThenStart();
        }
    }

    /** Android hands the service over a moment after the toggle, so wait instead of sending him back. */
    private void startWhenReady(int tries) {
        if (Setup.connected()) {
            pendingStart = false;
            Journal.clear();
            SessionService.start(this, pendingGoal);
            render();
            return;
        }
        if (tries <= 0 || !Setup.screenOn(this)) {
            pendingStart = false;
            Journal.setState(Journal.State.IDLE, Setup.explain(this));
            render();
            return;
        }
        handler.postDelayed(() -> startWhenReady(tries - 1), 250);
    }

    /** Re-checks for a few seconds, then redraws. Used by Retry and when coming back from Settings. */
    private void checkScreen(final int tries) {
        if (Setup.connected() || tries <= 0 || !Setup.screenOn(this)) {
            render();
            return;
        }
        handler.postDelayed(() -> checkScreen(tries - 1), 250);
    }

    private void speak() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what to do on the phone");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toString());
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "This phone has no speech recogniser.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (words != null && !words.isEmpty()) {
                String said = words.get(0);
                String already = goal.getText().toString().trim();
                goal.setText(already.isEmpty() ? said : already + " " + said);
                goal.setSelection(goal.getText().length());
            }
        }
    }



    private void render() {
        Journal.State s = Journal.state;
        chip.setText(label(s));
        if (chat != null) chat.setText(join(Journal.chat(40)));
        int color;
        switch (s) {
            case RUNNING:
            case WAITING:
                color = getColor(R.color.accent);
                break;
            case DONE:
                color = getColor(R.color.good);
                break;
            case FAILED:
                color = getColor(R.color.bad);
                break;
            case PAUSED:
                color = getColor(R.color.warn);
                break;
            default:
                color = getColor(R.color.dim);
        }
        chip.setTextColor(color);
        status.setText(Journal.status == null || Journal.status.isEmpty() ? "Nothing running." : Journal.status);
        plan.setText(Journal.plan == null ? "" : Journal.plan);
        List<String> lines = Journal.tail(16);
        log.setText(lines.isEmpty() ? "Nothing yet." : join(lines));
        String m = Journal.model;
        if (m == null || m.isEmpty()) m = Prefs.lastGoodModel();
        modelChip.setText(m == null || m.isEmpty() ? "" : m);

        boolean busy = s == Journal.State.RUNNING || s == Journal.State.WAITING;
        boolean active = s == Journal.State.RUNNING || s == Journal.State.WAITING;
        start.setText(s == Journal.State.PAUSED ? "Resume" : (active ? "Send" : (awaitingGo ? "Go" : "Start")));
        start.setEnabled(true);
        stop.setEnabled(busy || s == Journal.State.PAUSED);

        int sc = Setup.state(this);
        boolean on = sc != Setup.OFF;
        boolean live = sc == Setup.LIVE;
        boolean key = Prefs.hasKey();
        boolean need = !on || !live || !key;
        setupCard.setVisibility(need ? View.VISIBLE : View.GONE);
        if (need) {
            StringBuilder sb = new StringBuilder();
            if (!key) sb.append("No API key saved. ");
            if (sc != Setup.LIVE) sb.append(Setup.explain(this));
            sb.append("\n").append(Setup.diagnostic(this));
            String last = Crash.last(this);
            if (!last.isEmpty()) sb.append("\nLast error: ").append(last);
            setupWarn.setText(sb.toString().trim());
            setupBtn.setText(sc == Setup.REFUSED ? "App info" : (sc == Setup.OFF ? "Turn on" : (sc == Setup.STARTING ? "Retry" : "Setup")));
        }
        renderRuns();
    }



    private String label(Journal.State s) {
        switch (s) {
            case RUNNING:
                return "running";
            case WAITING:
                return "waiting";
            case PAUSED:
                return "paused";
            case DONE:
                return "done";
            case FAILED:
                return "failed";
            case STOPPED:
                return "stopped";
            default:
                return "idle";
        }
    }

    private static String join(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String s : lines) sb.append(s).append('\n');
        return sb.toString().trim();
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
        for (int i = 0; i < arr.length() && i < 6; i++) {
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
