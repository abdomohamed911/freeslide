package com.freeslide;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The five things the phone has to allow, one page at a time, each with one sentence of why and a
 * test that actually presses something and says pass or fail. Nothing here asks twice: a page he
 * skips stays skipped, and the app tells him later what that costs him.
 */
public final class SetupWizardActivity extends Activity {

    private static final int PAGE_ACCESSIBILITY = 0;
    private static final int PAGE_MICROPHONE = 1;
    private static final int PAGE_BATTERY = 2;
    private static final int PAGE_KEY = 3;
    private static final int PAGE_NOTIFICATIONS = 4;
    /** Reading what just arrived is its own permission, and its own page: a Settings row is not an ask. */
    private static final int PAGE_LISTENER = 5;
    private static final int PAGE_LAST = PAGE_LISTENER;

    private int page = PAGE_ACCESSIBILITY;
    private TextView title, why, result;
    private Button action, next, skip;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        // The introduction comes before the real steps, once. The permission and key steps are untouched.
        if (!Prefs.onboardingSeen()) {
            try {
                startActivity(new android.content.Intent(this, OnboardingActivity.class));
            } catch (Throwable t) {
                Journal.line("onboarding: could not open (" + Crash.firstLine(t) + "), so setup goes on");
            }
        }
        View v = build();
        setContentView(v);
        Insets.apply(v);
        show(page);
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        int pad = dp(22);
        root.setPadding(pad, dp(40), pad, pad);

        TextView count = new TextView(this);
        count.setTextSize(12f);
        count.setTextColor(getColor(R.color.text_dim));
        count.setText("SETUP");
        root.addView(count);

        title = new TextView(this);
        title.setTextSize(24f);
        title.setTextColor(getColor(R.color.text));
        title.setPadding(0, dp(10), 0, dp(10));
        root.addView(title);

        why = new TextView(this);
        why.setTextSize(15f);
        why.setTextColor(getColor(R.color.text_dim));
        why.setLineSpacing(dp(4), 1f);
        root.addView(why);

        result = new TextView(this);
        result.setTextSize(15f);
        result.setPadding(0, dp(18), 0, dp(18));
        result.setTextColor(getColor(R.color.text));
        root.addView(result);

        LinearLayout.LayoutParams grow = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(new View(this), grow);

        action = button("Test it now", R.color.accent);
        action.setOnClickListener(v -> act());
        root.addView(action);

        next = button("Next", R.color.surface_2);
        next.setOnClickListener(v -> {
            // Walking past the key with no key leaves a first run with an app that cannot do anything, and
            // nothing said. It warns and still moves on: someone may want to look around first, so it is a
            // warning, not a block.
            if (page == PAGE_KEY && !Prefs.hasKey()) {
                Journal.line("wizard: the key step was passed with no key, so he was warned");
                Toast.makeText(this, "No key yet. Until you add one, Freeslide cannot answer or act: it needs a "
                        + "model key in Settings, under MODEL AND BILLING.", Toast.LENGTH_LONG).show();
            }
            if (page < PAGE_LAST) {
                page++;
                show(page);
            } else {
                finish();
            }
        });
        root.addView(next);

        skip = button("Skip", R.color.surface);
        skip.setOnClickListener(v -> {
            if (page < PAGE_LAST) {
                page++;
                show(page);
            } else {
                finish();
            }
        });
        root.addView(skip);
        return root;
    }

    private Button button(String text, int colorRes) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(15f);
        b.setTextColor(getColor(R.color.on_accent));
        b.setBackgroundColor(getColor(colorRes));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    private void show(int which) {
        page = which;
        result.setText("");
        switch (which) {
            case PAGE_ACCESSIBILITY:
                title.setText("Let it see the screen");
                why.setText("Without this it cannot press anything, so a task can only talk. Android calls it an "
                        + "accessibility service; nothing leaves the phone except what the model needs to decide the "
                        + "next step.\n\nIf Android ever says the service is malfunctioning, that is its own safety "
                        + "switch: it blacklists a service that crashes repeatedly. The app now survives its own errors "
                        + "instead of falling over, and turning the switch off and on again clears the blacklist."
                        + "\n\nThe switch is in the accessibility list, under Freeslide screen control: this app cannot"
                        + " open that page directly on this version of Android, so this button opens the list.");
                action.setText("Open the switch");
                // The long sentence, not the status chip's short one: a person on this step needs to know which side
                // is off and what to look for, and "Screen control is off" alone is what they already knew.
                result.setText("Right now: " + (Setup.state(this) == Setup.OFF || Setup.state(this) == Setup.REFUSED
                        ? Setup.recovery(this) : Setup.explain(this)));
                break;
            case PAGE_MICROPHONE:
                title.setText("Let it hear you");
                why.setText("Only for voice. Typing works without it. Nothing is recorded unless a call is open.");
                action.setText("Allow the microphone");
                result.setText("Right now: " + (mic() ? "allowed" : "not allowed"));
                break;
            case PAGE_BATTERY:
                title.setText("Stop the phone killing it");
                why.setText("On some phones, and on Xiaomi in particular, a long task is killed in the background. "
                        + "This one setting is what stops that.");
                action.setText("Open battery settings");
                result.setText("Right now: " + (Setup.batteryFree(this) ? "unrestricted" : "the phone may still stop it"));
                break;
            case PAGE_KEY:
                title.setText("Give it a model key");
                why.setText("The app talks to Gemini with your own key. It is stored encrypted on this phone and never "
                        + "sent anywhere else.");
                boolean unknown = Prefs.billingTier() == Prices.Tier.UNKNOWN;
                action.setText(Prefs.hasKey() && unknown ? "Say my key is Free" : "Test the key");
                result.setText(Prefs.hasKey()
                        ? (unknown
                            ? "A key is saved. One thing left: say whether it belongs to a Free or a Paid project, or nothing can be sent."
                            : "A key is saved. Testing costs one call.")
                        : "No key saved yet.");
                break;
            case PAGE_LISTENER:
                title.setText("Let it read what just arrived");
                why.setText("Only so a question about a message, an alarm or a delivery can be answered from the "
                        + "notification itself. It reads the notification and nothing else, it never sends one, and "
                        + "nothing leaves the phone except what the model needs to answer.");
                action.setText("Open notification access");
                result.setText("Right now: " + (NotifSvc.ready()
                        ? "on. It can read what just arrived when you ask."
                        : "off. Turn Freeslide on in the list that opens."));
                break;
            default:
                title.setText("Notifications, if you want them");
                why.setText("Only so a long task can tell you it is done while you are in another app. Say no and it "
                        + "will not ask again.");
                action.setText("Allow notifications");
                result.setText("Right now: " + (notificationsAllowed() ? "allowed" : "not allowed"));
                break;
        }
        skip.setVisibility(which == PAGE_NOTIFICATIONS ? View.GONE : View.VISIBLE);
        next.setText(which == PAGE_LAST ? "Done" : "Next");
    }

    private void act() {
        switch (page) {
            case PAGE_ACCESSIBILITY:
                // The specific switch, not the list: the tester landed on a page that was not the accessibility
                // list at all, and the list also makes him find Freeslide among every service on the phone.
                Journal.line("wizard: opening the screen control switch, not the list");
                Setup.openScreenDetail(this);
                break;
            case PAGE_MICROPHONE:
                if (Build.VERSION.SDK_INT >= 23 && !mic()) {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7);
                } else {
                    pass("The microphone is already allowed.");
                }
                break;
            case PAGE_BATTERY:
                Setup.askBattery(this);
                break;
            case PAGE_KEY:
                if (Prefs.hasKey() && Prefs.billingTier() == Prices.Tier.UNKNOWN) {
                    Prefs.setBillingTier(Prices.Tier.FREE);
                    Journal.line("billing: the owner said the key is on a Free project, from the setup wizard");
                    pass("Saved: this key is on a Free project. Now test it.");
                    return;
                }
                if (!Prefs.hasKey()) {
                    result.setText("No key yet. Open Settings and paste one, then come back and test it.");
                    startActivity(new Intent(this, SetupActivity.class)
                            .putExtra(SetupActivity.EXTRA_FOCUS_KEY, true));
                    return;
                }
                result.setText("Testing with one short call to the cheapest model...");
                new Thread(() -> {
                    final String out = Model.test();
                    runOnUiThread(() -> result.setText(out));
                }, "wizard-key-test").start();
                break;
            case PAGE_LISTENER:
                try {
                    startActivity(new android.content.Intent(
                            android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    Journal.line("wizard: notification access opened");
                } catch (Throwable t) {
                    result.setText("This phone has no notification access screen.");
                    Journal.line("wizard: no notification access screen: " + Crash.firstLine(t));
                }
                break;
            default:
                if (Build.VERSION.SDK_INT >= 33 && !notificationsAllowed()) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 8);
                } else {
                    pass("Notifications are already allowed.");
                }
                break;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back from a settings page is the moment to say whether it worked.
        if (page == PAGE_ACCESSIBILITY) {
            result.setText("Right now: " + (Setup.state(this) == Setup.OFF || Setup.state(this) == Setup.REFUSED
                    ? Setup.recovery(this) : Setup.explain(this)));
            if (Setup.state(this) == Setup.LIVE) pass("It can see the screen.");
        } else if (page == PAGE_BATTERY && Setup.batteryFree(this)) {
            pass("Unrestricted. The phone will not stop a long task.");
        } else if (page == PAGE_KEY) {
            // The key step kept saying "No key yet" after the key had been saved and tested on the next step, because
            // its line was only written when the step opened. It is written again every time the step comes back, so
            // the person who just saved a key is not told they have not.
            result.setText(Prefs.hasKey()
                    ? (Prefs.billingTier() == Prices.Tier.UNKNOWN
                    ? "A key is saved. Tap the button to say which project it belongs to."
                    : "A key is saved and it is on a " + Prefs.billingTier().name().toLowerCase(java.util.Locale.ROOT)
                    + " project. Tap to test it again.")
                    : "No key yet. Open Settings and paste one, then come back and test it.");
        } else if (page == PAGE_LISTENER) {
            result.setText("Right now: " + (NotifSvc.ready()
                    ? "on. It can read what just arrived when you ask."
                    : "off. Turn Freeslide on in the list, then come back."));
            if (NotifSvc.ready()) pass("It can read what just arrived.");
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] granted) {
        super.onRequestPermissionsResult(code, perms, granted);
        boolean ok = granted != null && granted.length > 0 && granted[0] == PackageManager.PERMISSION_GRANTED;
        if (code == 7) {
            if (ok) pass("The microphone is allowed.");
            else result.setText("Not allowed. Voice will not start until it is. You can change it in Settings, Apps.");
        } else if (code == 8) {
            if (ok) pass("Notifications are allowed.");
            else result.setText("Not allowed. That is fine: a task still runs, it just cannot tell you when it is done.");
        }
    }

    private void pass(String text) {
        result.setTextColor(getColor(R.color.good));
        result.setText(text);
    }

    private boolean mic() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean notificationsAllowed() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    public static void open(Activity from) {
        from.startActivity(new Intent(from, SetupWizardActivity.class));
    }
}
