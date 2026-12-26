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

    private EditText goal, baseUrl, model, key;
    private Button start, stop, mic, save, test, setupBtn, setupRow;
    private TextView status, plan, log, chip, testResult, setupWarn, modelChip;
    private LinearLayout runs, setupCard;
    private Switch apiSwitch, apiLan, relaySwitch, askRisky;
    private TextView apiToken, apiHint, relayHint, aiKeyView;
    private Button apiNew;
    private EditText relayUrl, relayKey;

    private final Runnable refresh = this::render;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean pendingStart = false;
    private boolean notifyAsked = false;
    private boolean awaitingBattery = false;
    private String pendingGoal = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Crash.install(this);
        setContentView(R.layout.activity_main);

        goal = findViewById(R.id.goal);
        baseUrl = findViewById(R.id.baseUrl);
        model = findViewById(R.id.model);
        key = findViewById(R.id.key);
        start = findViewById(R.id.start);
        stop = findViewById(R.id.stop);
        mic = findViewById(R.id.mic);
        save = findViewById(R.id.save);
        test = findViewById(R.id.test);
        setupBtn = findViewById(R.id.setupBtn);
        setupRow = findViewById(R.id.setupRow);
        status = findViewById(R.id.status);
        plan = findViewById(R.id.plan);
        log = findViewById(R.id.log);
        chip = findViewById(R.id.chip);
        modelChip = findViewById(R.id.modelChip);
        testResult = findViewById(R.id.testResult);
        setupWarn = findViewById(R.id.setupWarn);
        runs = findViewById(R.id.runs);
        setupCard = findViewById(R.id.setupCard);
        apiSwitch = findViewById(R.id.apiSwitch);
        apiLan = findViewById(R.id.apiLan);
        apiToken = findViewById(R.id.apiToken);
        apiHint = findViewById(R.id.apiHint);
        apiNew = findViewById(R.id.apiNew);
        relaySwitch = findViewById(R.id.relaySwitch);
        relayUrl = findViewById(R.id.relayUrl);
        relayKey = findViewById(R.id.relayKey);
        relayHint = findViewById(R.id.relayHint);
        aiKeyView = findViewById(R.id.aiKeyView);
        aiKeyView.setText(Prefs.aiKey());
        findViewById(R.id.revoke).setOnClickListener(v -> {
            Prefs.rotateAiKey();
            stopService(new Intent(this, RelayService.class));
            relaySwitch.setChecked(false);
            aiKeyView.setText(Prefs.aiKey());
            Journal.line("relay cut off and the AI key replaced");
            Toast.makeText(this, "Cut off. The old key stops working, a new one is on screen.", Toast.LENGTH_LONG).show();
            render();
        });
        relayUrl.setText(Prefs.relayUrl());
        if (!Prefs.relayKey().isEmpty()) {
            relayKey.setText(Prefs.relayKey());
        }
        relaySwitch.setOnCheckedChangeListener((v, on) -> {
            Prefs.setRelayUrl(relayUrl.getText().toString());
            Prefs.setRelayKey(relayKey.getText().toString());
            if (on) startService(new Intent(this, RelayService.class));
            else stopService(new Intent(this, RelayService.class));
            render();
        });

        apiSwitch.setOnCheckedChangeListener((v, on) -> {
            if (on) startService(new Intent(this, ApiService.class));
            else stopService(new Intent(this, ApiService.class));
            render();
        });
        apiLan.setOnCheckedChangeListener((v, on) -> {
            Prefs.setApiLan(on);
            if (HttpApi.running()) {
                stopService(new Intent(this, ApiService.class));
                startService(new Intent(this, ApiService.class));
            }
            render();
        });
        apiNew.setOnClickListener(v -> {
            Prefs.newApiToken();
            render();
            Toast.makeText(this, "New token. The old one stops working.", Toast.LENGTH_SHORT).show();
        });

        baseUrl.setText(Prefs.baseUrl());
        model.setText(Prefs.model());
        if (Prefs.hasKey()) {
            key.setText("saved");
            key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }

        start.setOnClickListener(v -> begin());
        stop.setOnClickListener(v -> SessionService.stop(this));
        mic.setOnClickListener(v -> speak());
        save.setOnClickListener(v -> saveSettings());
        test.setOnClickListener(v -> runTest());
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
        Prefs.setRelayUrl(relayUrl.getText().toString());
        String k = relayKey.getText().toString().trim();
        if (!k.isEmpty()) Prefs.setRelayKey(k);
        super.onPause();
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

    private void saveSettings() {
        Prefs.setBaseUrl(baseUrl.getText().toString());
        Prefs.setModel(model.getText().toString());
        String k = key.getText().toString().trim();
        if (!k.isEmpty() && !k.equals("saved")) Prefs.setApiKey(k);
        key.setText(Prefs.hasKey() ? "saved" : "");
        Toast.makeText(this, "Saved.", Toast.LENGTH_SHORT).show();
        render();
    }

    private void runTest() {
        saveSettings();
        test.setEnabled(false);
        testResult.setText("asking each model in the list...");
        new Thread(() -> {
            final String out = Model.test();
            runOnUiThread(() -> {
                testResult.setText(out);
                test.setEnabled(true);
                render();
            });
        }, "test").start();
    }

    private void render() {
        Journal.State s = Journal.state;
        chip.setText(label(s));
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
        start.setText(s == Journal.State.PAUSED ? "Resume" : "Start");
        start.setEnabled(!busy);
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
        renderApi();
        renderRelay();
        renderRuns();
    }

    private void renderRelay() {
        boolean on = Relay.running();
        if (relaySwitch.isChecked() != on) relaySwitch.setChecked(on);
        if (on) {
            relayHint.setText(Relay.connected()
                    ? "Connected to " + Prefs.relayUrl().replace("https://", "") + ". An AI with the relay key can drive this phone now."
                    : "Dialling " + Prefs.relayUrl().replace("https://", "") + (Relay.lastError().isEmpty() ? "" : " (" + Relay.lastError() + ")"));
        } else {
            relayHint.setText("Off. Turn it on once and the phone stays reachable from anywhere, on mobile data too.");
        }
        if (aiKeyView != null && !Prefs.aiKey().equals(aiKeyView.getText().toString())) aiKeyView.setText(Prefs.aiKey());
    }

    private void renderApi() {
        boolean on = HttpApi.running();
        if (apiSwitch.isChecked() != on) apiSwitch.setChecked(on);
        if (apiLan.isChecked() != Prefs.apiLan()) apiLan.setChecked(Prefs.apiLan());
        apiToken.setText(Prefs.apiToken());
        String host = Prefs.apiLan() ? "the phone's Wi-Fi address" : "127.0.0.1";
        apiHint.setText(on
                ? "Listening on http://" + host + ":" + Prefs.apiPort() + ". Send Authorization: Bearer <the token above>. GET / lists every endpoint."
                : "Off. Turn it on and another app, or an AI through a tunnel, can read the screen and act with this token.");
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
