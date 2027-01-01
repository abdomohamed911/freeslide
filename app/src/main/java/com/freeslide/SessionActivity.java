package com.freeslide;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The call screen: the only place a call lives. Everything on it is drawn from one snapshot, so what
 * it shows cannot disagree with what the call is doing.
 */
public final class SessionActivity extends Activity implements SessionMachine.Listener {

    /** The call screen that is on show, so a stop can take it away and leave the app usable. */
    private static volatile SessionActivity showing;

    /**
     * Takes the call screen away after a session has ended. Without this the screen stayed in front in
     * its ended state, the app's own Live button was behind it, and pressing Live again did nothing
     * because there was nothing to press: the second and third calls of a run never started.
     */
    public static void dismiss() {
        final SessionActivity a = showing;
        showing = null;
        if (a == null) return;
        try {
            a.runOnUiThread(() -> {
                try {
                    a.finish();
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private TextView chip, line, timer, transcript, codeView, causeView, fixView;
    private Button end, retry, copy, pause;
    private LinearLayout errorBox;
    private final Handler tick = new Handler(Looper.getMainLooper());
    private long startedAt = 0;
    private int shown = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        // The call belongs to the service, not to this screen: leaving the screen must not end it.
        try {
            startService(new Intent(this, SessionService.class));
        } catch (Throwable ignored) {
        }
        View v = build();
        setContentView(v);
        Insets.apply(v);
        SessionMachine.listen(this);
        if (Live.active) startedAt = System.currentTimeMillis();
        tick.post(ticker);
        tick.post(orbTick);
    }

    @Override
    protected void onResume() {
        super.onResume();
        showing = this;
        // The call has PAUSE, STOP and END CALL of its own, and a floating bar over it covers the first
        // line of the transcript. The bar goes for as long as this screen is up.
        Overlay.muteForCall();
    }

    @Override
    protected void onPause() {
        if (showing == this) showing = null;
        Overlay.unmuteAfterCall();
        super.onPause();
    }

    protected void onDestroy() {
        tick.removeCallbacksAndMessages(null);
        SessionMachine.listen(null);
        super.onDestroy();
    }

    private OrbView orb;
    private LevelBars bars;
    private TextView orbCaption;
    private final Runnable orbTick = new Runnable() {
        @Override
        public void run() {
            SessionMachine.Snapshot snap = SessionMachine.current();
            String state = snap == null || snap.state == null ? "ERROR" : snap.state.name();
            if (orb != null) {
                orb.setLook(Orb.look(state));
                float mic = Live.micLevel;
                float out = Live.outLevel;
                orb.setLevel(out > 0.01f ? out : mic);
            }
            if (bars != null) bars.setLevel(Live.outLevel > 0.01f ? Live.outLevel : Live.micLevel);
            if (orbCaption != null) orbCaption.setText(VoiceText.caption(state));
            if (pause != null) pause.setText(VoiceText.pauseLabel(state));
            tick.postDelayed(this, 100);
        }
    };

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        int pad = dp(18);
        root.setPadding(pad, dp(28), pad, pad);

        // The orb, then the state's own words under it: no paraphrase of what the call is doing.
        orb = new OrbView(this);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(240));
        orb.setLayoutParams(op);
        orb.setContentDescription("Orb. Tap to interrupt");
        orb.setOnClickListener(v -> Live.interrupt());
        root.addView(orb);
        orbCaption = new TextView(this);
        orbCaption.setTextSize(13f);
        orbCaption.setGravity(Gravity.CENTER);
        orbCaption.setTextColor(getColor(R.color.text_dim));
        orbCaption.setText(VoiceText.caption("SETUP"));
        root.addView(orbCaption);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        chip = new TextView(this);
        chip.setTextSize(15f);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setTextColor(getColor(R.color.text));
        timer = new TextView(this);
        timer.setTextSize(13f);
        timer.setTextColor(getColor(R.color.text_dim));
        timer.setGravity(Gravity.END);
        LinearLayout.LayoutParams grow = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        top.addView(chip, grow);
        top.addView(timer);
        root.addView(top);

        line = new TextView(this);
        line.setTextSize(14f);
        line.setTextColor(getColor(R.color.text_dim));
        line.setPadding(0, dp(8), 0, dp(10));
        root.addView(line);

        ScrollView sc = new ScrollView(this);
        sc.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        transcript = new TextView(this);
        transcript.setTextSize(14f);
        transcript.setTextColor(getColor(R.color.text));
        transcript.setLineSpacing(dp(3), 1f);
        sc.addView(transcript);
        root.addView(sc);

        errorBox = new LinearLayout(this);
        errorBox.setOrientation(LinearLayout.VERTICAL);
        errorBox.setVisibility(View.GONE);
        errorBox.setBackgroundColor(getColor(R.color.surface_2));
        int ep = dp(12);
        errorBox.setPadding(ep, ep, ep, ep);
        codeView = new TextView(this);
        codeView.setTextSize(13f);
        codeView.setTypeface(Typeface.DEFAULT_BOLD);
        codeView.setTextColor(getColor(R.color.danger));
        causeView = new TextView(this);
        causeView.setTextSize(14f);
        causeView.setTextColor(getColor(R.color.text));
        causeView.setPadding(0, dp(4), 0, dp(4));
        fixView = new TextView(this);
        fixView.setTextSize(14f);
        fixView.setTextColor(getColor(R.color.warn));
        errorBox.addView(codeView);
        errorBox.addView(causeView);
        errorBox.addView(fixView);
        root.addView(errorBox);

        // The picker is one tap from here, and it is a real screen with real names.
        Button voiceBtn = button("Voice", R.color.surface_2);
        voiceBtn.setContentDescription("Choose a voice");
        voiceBtn.setOnClickListener(v -> startActivity(new android.content.Intent(this, VoicePickerActivity.class)));
        root.addView(voiceBtn);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(12), 0, 0);
        pause = button("Pause", R.color.surface_2);
        pause.setOnClickListener(v -> {
            SessionMachine.State s = SessionMachine.current().state;
            if (s == SessionMachine.State.PAUSED) {
                Live.resumeListening();
                SessionMachine.apply(SessionMachine.Event.RESUME);
            } else {
                Live.pauseListening();
                SessionMachine.apply(SessionMachine.Event.PAUSE);
            }
        });
        retry = button("Try again", R.color.accent);
        retry.setOnClickListener(v -> startSession());
        copy = button("Copy details", R.color.surface_2);
        copy.setOnClickListener(v -> {
            SessionMachine.Snapshot s = SessionMachine.current();
            String text = Errors.report(this, s);
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Freeslide details", text));
                Toast.makeText(this, "Copied. Nothing private is in it.", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(this, "Could not copy.", Toast.LENGTH_SHORT).show();
            }
        });
        end = button("End call", R.color.danger);
        end.setOnClickListener(v -> {
            Live.stop();
            SessionMachine.apply(SessionMachine.Event.END);
            // Ending a call has to leave the person somewhere: the chat, with the call closed and the
            // microphone off, not a blank back stack.
            try {
                startActivity(new android.content.Intent(this, MainActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
            } catch (Throwable t) {
                Journal.line("call: could not go back to the chat: " + Crash.firstLine(t));
            }
            finish();
        });
        // Try again and Copy details belong to an error, not to the bottom row.
        buttons.addView(retry);
        buttons.addView(copy);
        root.addView(buttons);

        // The bottom row, as the reference has it: pause on the left, the level in the middle, the red
        // close on the right. Each is a 56 dp target, and the close keeps the End call behaviour.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(0, dp(12), 0, 0);
        LinearLayout.LayoutParams pauseLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        pause.setLayoutParams(pauseLp);
        pause.setContentDescription("Pause the call");
        bottom.addView(pause);
        bars = new LevelBars(this);
        LinearLayout.LayoutParams barsLp = new LinearLayout.LayoutParams(0, dp(56), 1f);
        bars.setLayoutParams(barsLp);
        bottom.addView(bars);
        end.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        end.setText("Close");
        end.setContentDescription("End the call");
        bottom.addView(end);
        root.addView(bottom);
        return root;
    }

    private Button button(String text, int colorRes) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13f);
        b.setTextColor(getColor(R.color.on_accent));
        b.setBackgroundColor(getColor(colorRes));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void startSession() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            SessionMachine.apply(SessionMachine.Event.MICROPHONE_ASKED);
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 7);
            return;
        }
        if (!Prefs.hasKey()) {
            SessionMachine.apply(SessionMachine.Event.FAILED, "There is no model key saved on this phone.");
            return;
        }
        if (!Prefs.voiceAvailable()) {
            SessionMachine.apply(SessionMachine.Event.FAILED, Prefs.voiceUnavailableWhy());
            return;
        }
        Journal.line("call: start pressed, opening a voice session");
        SessionMachine.apply(SessionMachine.Event.START);
        startedAt = System.currentTimeMillis();
        new Thread(() -> {
            final boolean ok = Live.start(this);
            if (!ok) {
                SessionMachine.apply(SessionMachine.Event.FAILED, Live.lastProblem());
            }
        }, "call-start").start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] granted) {
        super.onRequestPermissionsResult(code, perms, granted);
        boolean ok = granted != null && granted.length > 0 && granted[0] == PackageManager.PERMISSION_GRANTED;
        SessionMachine.apply(SessionMachine.Event.MICROPHONE_ANSWERED);
        if (ok) startSession();
        else SessionMachine.apply(SessionMachine.Event.FAILED, "The microphone permission was refused.");
    }

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            SessionMachine.Snapshot s = SessionMachine.current();
            if (s.timing && startedAt > 0) {
                long secs = (System.currentTimeMillis() - startedAt) / 1000;
                timer.setText(String.format(java.util.Locale.US, "%d:%02d", secs / 60, secs % 60));
            } else {
                timer.setText("");
            }
            tick.postDelayed(this, 500);
        }
    };

    @Override
    public void onSession(SessionMachine.Snapshot s) {
        runOnUiThread(() -> {
            // The call screen shows the run's own state when the run needs something: a call that says "Listening"
            // while the run is waiting on a permission is the two-surfaces-disagree bug in one line.
            chip.setText(Journal.agent == AgentState.S.AUTONOMOUS
                    ? label(s.state)
                    : AgentState.label(Journal.agent));
            chip.setTextColor(color(s.state));
            // And while the run is waiting, the line under it is the run's own sentence, the same one the shade and
            // the chat carry: "waiting for you" alone never said what was being waited on.
            boolean runWaiting = Journal.state == Journal.State.WAITING
                    && Journal.status != null && !Journal.status.trim().isEmpty();
            line.setText(runWaiting ? Journal.status : s.line);
            boolean err = s.state == SessionMachine.State.ERROR;
            errorBox.setVisibility(err ? View.VISIBLE : View.GONE);
            if (err) {
                Errors.Info info = Errors.byCode(s.code);
                codeView.setText(info.code);
                causeView.setText(info.cause);
                fixView.setText(info.fix);
            }
            retry.setVisibility(err ? View.VISIBLE : View.GONE);
            copy.setVisibility(err ? View.VISIBLE : View.GONE);
            pause.setVisibility(s.state == SessionMachine.State.LISTENING || s.state == SessionMachine.State.PAUSED
                    ? View.VISIBLE : View.GONE);
            end.setText(s.state == SessionMachine.State.ENDED ? "Close" : "End call");
            if (s.state == SessionMachine.State.READY) startSession();
            showTranscript();
        });
    }

    private void showTranscript() {
        String id = Chats.openId();
        java.util.List<Chats.Msg> msgs = Chats.last(id, 20);
        if (msgs.size() == shown) return;
        shown = msgs.size();
        StringBuilder sb = new StringBuilder();
        for (Chats.Msg m : msgs) {
            sb.append("you".equals(m.who) ? "You: " : "Freeslide: ").append(m.text).append("\n\n");
        }
        transcript.setText(sb.toString().trim());
    }

    private String label(SessionMachine.State s) {
        switch (s) {
            case SETUP: return "Setup needed";
            case NEEDS_PERMISSION: return "Microphone";
            case READY: return "Ready";
            case CONNECTING: return "Connecting";
            case LISTENING: return "Listening";
            case WORKING: return "Working";
            case WAITING_APPROVAL: return "Your call";
            case PAUSED: return "Paused";
            case ENDED: return "Ended";
            case ERROR: return "Stopped";
            default: return "";
        }
    }

    private int color(SessionMachine.State s) {
        switch (s) {
            case LISTENING: return getColor(R.color.good);
            case WORKING: return getColor(R.color.accent);
            case WAITING_APPROVAL: return getColor(R.color.warn);
            case ERROR: return getColor(R.color.danger);
            case CONNECTING: return getColor(R.color.accent);
            default: return getColor(R.color.text);
        }
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    public static void open(Activity from) {
        from.startActivity(new Intent(from, SessionActivity.class));
    }
}
