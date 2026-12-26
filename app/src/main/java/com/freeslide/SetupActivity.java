package com.freeslide;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class SetupActivity extends Activity {

    private LinearLayout rows;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        setContentView(R.layout.activity_setup);
        rows = findViewById(R.id.rows);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void build() {
        rows.removeAllViews();

        boolean screen = Setup.screenOn(this) && Screen.I != null;
        row("Screen control",
                screen ? "on, this app can read the screen and tap"
                        : "off. Android needs this before any task can run. If Android will not let you switch it on, open App info, the three dot menu, then Allow restricted settings.",
                screen ? null : "Turn on",
                () -> Setup.openScreen(this),
                screen);

        boolean notif = Setup.notificationsOn(this);
        row("Notifications",
                notif ? "on, the agent can read your last notifications"
                        : "off. Only needed for tasks that ask about notifications",
                notif ? null : "Turn on",
                () -> Setup.openNotifications(this),
                notif);

        boolean battery = Setup.batteryFree(this);
        row("Battery",
                battery ? "unrestricted, the system will not freeze a run"
                        : "not unrestricted. Long tasks can be killed in the background",
                battery ? null : "Allow",
                () -> Setup.askBattery(this),
                battery);

        boolean key = Prefs.hasKey();
        row("API key",
                key ? "saved on this phone, encrypted with the Android keystore"
                        : "not set. Paste a key on the main screen",
                null, null, key);

        int cap = Prefs.maxSteps();
        row("Runaway ceiling",
                cap == 0
                        ? "off. A task runs until it is finished or until it stops itself for making no progress. Stop is the brake."
                        : cap + " steps, a guard only. A task usually stops earlier, on its own, when it stops making progress. Each step is one model call, so a runaway run spends your quota.",
                "Change", () -> askCeiling(), true);

        boolean dec = Prefs.decider();
        row("Second opinion",
                dec
                        ? "on. One extra small call per step to the fastest model, answering only: is it done, is this risky, has it gone off track. It cannot rewrite the plan, and the run carries on if it fails. It doubles the requests a task makes."
                        : "off. One request per step. Turning it on adds a second small request per step, and ends tasks that forget to say they are finished.",
                "Change", () -> {
                    Prefs.setDecider(!Prefs.decider());
                    build();
                }, dec);

        row("App info",
                "Autostart and battery live here on HyperOS. Turn Autostart on.",
                "Open", () -> Setup.openAppInfo(this), true);

        row("Screen on",
                "A task needs the screen on and unlocked. Locking the phone stops it.",
                null, null, true);
    }

    private void askCeiling() {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(Prefs.maxSteps()));
        in.setHint("0 turns it off");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Runaway ceiling")
                .setMessage("A task stops on its own when it stops making progress: the same screen for four steps, "
                        + "or five actions in a row that change nothing. This number is the hard guard on top of that, "
                        + "for when something goes wrong. 0 removes it. Every step is one model call, so on a free key a "
                        + "long run uses up the daily allowance.")
                .setView(in)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        Prefs.setMaxSteps(Integer.parseInt(in.getText().toString().trim()));
                    } catch (Throwable ignored) {
                    }
                    build();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void row(String title, String state, String action, Runnable onClick, boolean good) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_card);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15f);
        t.setTextColor(getColor(R.color.text));
        box.addView(t);

        TextView s = new TextView(this);
        s.setText(state);
        s.setTextSize(12.5f);
        s.setTextColor(good ? getColor(R.color.dim) : getColor(R.color.warn));
        s.setPadding(0, dp(4), 0, 0);
        box.addView(s);

        if (action != null && onClick != null) {
            Button b = new Button(this);
            b.setText(action);
            b.setTextSize(12f);
            b.setTextColor(getColor(R.color.text));
            b.setBackgroundResource(R.drawable.bg_btn);
            b.setAllCaps(false);
            b.setPadding(dp(14), 0, dp(14), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
            lp.topMargin = dp(10);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> onClick.run());
            box.addView(b);
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        rows.addView(box, lp);
    }
}
