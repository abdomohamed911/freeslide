package com.freeslide;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class SetupActivity extends Activity {

    private LinearLayout rows;
    private EditText baseUrl, model, key, relayUrl, relayKey;
    private Button save, test;
    private TextView testResult, relayHint, apiHint, apiToken, aiKeyView;
    private Switch apiSwitch, apiLan, relaySwitch;
    private Button apiNew;
    private final android.os.Handler tick = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Notifications are how a question about "my last message" can be answered without opening anything. */
    private void notifAccess() {
        android.widget.TextView state = findViewById(R.id.notifState);
        state.setText(NotifSvc.ready()
                ? "Notifications: on. It can read what just arrived when you ask."
                : "Notifications: off. Turn this on so it can read what just arrived when you ask.");
        findViewById(R.id.notifAccess).setOnClickListener(v -> {
            try {
                startActivity(new android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (Throwable t) {
                android.widget.Toast.makeText(this, "This phone has no notification access screen.",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }

    /** One fixed task, so we can see whether the model answers in the shape the parser reads. */
    private void selfTest() {
        final android.widget.Button run = findViewById(R.id.testModel);
        final android.widget.TextView out = findViewById(R.id.testModelOut);
        run.setOnClickListener(v -> {
            out.setText("sending one small task to the model...");
            run.setEnabled(false);
            new Thread(() -> {
                String reply = "";
                String error = "";
                try {
                    java.util.List<Msg> msgs = new java.util.ArrayList<>();
                    msgs.add(new Msg("system", Runner.SYSTEM, null));
                    msgs.add(new Msg("user", "TASK: open the settings app", null));
                    msgs.add(new Msg("user", "step 1 of 30 | app: com.android.settings | screen 1080x2400 | 0s into the task\n"
                            + Device.facts(SetupActivity.this)
                            + "\nelements:\n#1 [Button] \"Settings\" click @540,300\n#2 [TextView] \"Search settings\" click @540,600\n"
                            + "what your last commands did:\n(nothing yet)\n", null));
                    Model.Result r = Model.send(msgs, new Model.Cb() {
                        public void onDelta(String s) { }
                        public void onNote(String s) { }
                        public boolean stopped() { return false; }
                    });
                    if (r != null) {
                        reply = r.text == null ? "" : r.text;
                        if (r.error != null) error = r.error;
                    }
                } catch (Throwable t) {
                    error = t.getClass().getSimpleName();
                }
                final String rep = reply;
                final String err = error;
                runOnUiThread(() -> {
                    run.setEnabled(true);
                    out.setText(report(rep, err));
                });
            }, "selftest").start();
        });
    }

    private String report(String reply, String error) {
        StringBuilder sb = new StringBuilder();
        sb.append("WHAT CAME BACK:\n");
        sb.append(reply == null || reply.trim().isEmpty() ? "(nothing)" : reply.trim()).append("\n\n");
        java.util.List<String> lines = Runner.parseLines(reply);
        sb.append("LINES THE PARSER SAW (").append(lines.size()).append("):\n");
        int actions = 0;
        for (String l : lines) {
            boolean a = Runner.isAction(l);
            if (a) actions++;
            sb.append(a ? "  ACTION   " : "  no action  ").append(l).append('\n');
        }
        sb.append("\nVERDICT: ");
        if (actions > 0) {
            sb.append("the parser found ").append(actions).append(" action(s), so the model is answering in the right shape.");
        } else if (lines.isEmpty()) {
            sb.append("the reply was empty. That is the model or the key, not the parser.");
        } else {
            sb.append("the model answered with no action at all. That is the model being asked the wrong thing, not the parser dropping it.");
        }
        if (error != null && !error.isEmpty()) sb.append("\n\nERROR: ").append(error);
        return sb.toString();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        setContentView(R.layout.activity_setup);
        Insets.apply(findViewById(R.id.root));
        // Two rows that belong in the settings groups and had no home: the voice, and About.
        try {
            LinearLayout rows = findViewById(R.id.rows);
            if (rows != null) {

                android.widget.TextView voiceHead = new android.widget.TextView(this);
                voiceHead.setText("VOICE");
                voiceHead.setTextSize(13f);
                voiceHead.setTextColor(getColor(R.color.accent));
                voiceHead.setPadding(0, dp(20), 0, dp(4));
                rows.addView(voiceHead);
                Button voice = new Button(this);
                voice.setText("Choose a voice");
                voice.setContentDescription("Choose the voice the live call uses");
                voice.setOnClickListener(v -> startActivity(
                        new android.content.Intent(this, VoicePickerActivity.class)));
                rows.addView(voice);

                android.widget.TextView aboutHead = new android.widget.TextView(this);
                aboutHead.setText("ABOUT");
                aboutHead.setTextSize(13f);
                aboutHead.setTextColor(getColor(R.color.accent));
                aboutHead.setPadding(0, dp(20), 0, dp(4));
                rows.addView(aboutHead);
                android.widget.TextView about = new android.widget.TextView(this);
                about.setText("Freeslide " + Version.line());
                about.setTextSize(15f);
                about.setTextColor(getColor(R.color.text));
                about.setContentDescription("Freeslide version " + Version.line());
                // Seven taps on the version line, the Android convention: nobody who is not looking for it
                // meets the diagnostics, and a test phone can reach them in ten seconds.
                final int[] taps = {0};
                about.setOnClickListener(v -> {
                    taps[0]++;
                    if (taps[0] >= 7) {
                        taps[0] = 0;
                        Prefs.setDiagnostics(!Prefs.diagnostics());
                        Journal.line("settings: diagnostics " + (Prefs.diagnostics() ? "on" : "off"));
                        Toast.makeText(this, Prefs.diagnostics()
                                ? "Diagnostics on. The ledger card is at the bottom of this screen."
                                : "Diagnostics off.", Toast.LENGTH_LONG).show();
                        build();
                    } else if (taps[0] >= 4) {
                        Toast.makeText(this, (7 - taps[0]) + " more taps for diagnostics", Toast.LENGTH_SHORT).show();
                    }
                });
                rows.addView(about);
            }
        } catch (Throwable t) {
            Journal.line("settings: the voice and about rows could not be added (" + Crash.firstLine(t) + ")");
        }
        MainActivity.applyInsets(findViewById(R.id.root));
        rows = findViewById(R.id.rows);
        selfTest();
        notifAccess();
        android.widget.Switch ask = findViewById(R.id.askRisky);
        ask.setChecked(Prefs.askRisky());
        ask.setOnCheckedChangeListener((v, on) -> Prefs.setAskRisky(on));
        android.widget.Switch clean = findViewById(R.id.cleanMode);
        if (clean != null) {
            clean.setChecked(Prefs.clean());
            clean.setOnCheckedChangeListener((v, on) -> {
                Prefs.setClean(on);
                Journal.line("clean mode: " + (on ? "on" : "off"));
            });
        }
        wireSettings();
    }

    @Override
    protected void onStart() {
        super.onStart();
        // The wizard's "Test the key" sent him here for a key. The key box is below the fold on a default
        // display, so the screen opens at the box instead of at the top of Settings.
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_FOCUS_KEY, false)) {
            getIntent().removeExtra(EXTRA_FOCUS_KEY);
            final android.view.View box = findViewById(R.id.key);
            final android.view.View root = findViewById(R.id.root);
            if (box != null) {
                // Scroll first, focus after: focusing raises the keyboard, and a page scrolled under an open
                // keyboard leaves the owner on a screen he cannot swipe because the swipe starts on the keys.
                box.postDelayed(() -> {
                    box.requestRectangleOnScreen(
                            new android.graphics.Rect(0, 0, box.getWidth(), box.getHeight()), false);
                    if (root instanceof android.widget.ScrollView) {
                        int y = box.getTop() + ((android.view.View) box.getParent()).getTop();
                        ((android.widget.ScrollView) root).smoothScrollTo(0, Math.max(0, y - dp(24)));
                    }
                    Journal.line("settings: opened at the key box");
                    box.postDelayed(() -> box.requestFocus(), 350);
                }, 250);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The sheet can change a setting this screen shows, and the row kept reading the value it had when the screen
        // was first built: Action speed said "Fast" while the sheet's own choice was Balanced.
        try {
            build();
        } catch (Throwable ignored) {
        }
        build();
        renderMachine();
        // The notification row is read again here, not only in onCreate: granting access in Android's own
        // list and coming back still showed "Notifications: off", because the row never looked again.
        notifAccess();
        tick.postDelayed(this::tickOnce, 2000);
    }

    @Override
    protected void onPause() {
        tick.removeCallbacksAndMessages(null);
        super.onPause();
    }

    private void tickOnce() {
        renderMachine();
        tick.postDelayed(this::tickOnce, 2000);
    }

    /** The model, the relay and the local API: everything that is set once and then forgotten. */
    private void wireSettings() {
        baseUrl = findViewById(R.id.baseUrl);
        model = findViewById(R.id.model);
        key = findViewById(R.id.key);
        save = findViewById(R.id.save);
        test = findViewById(R.id.test);
        testResult = findViewById(R.id.testResult);
        keepSaveInView();
        relaySwitch = findViewById(R.id.relaySwitch);
        relayUrl = findViewById(R.id.relayUrl);
        relayKey = findViewById(R.id.relayKey);
        relayHint = findViewById(R.id.relayHint);
        aiKeyView = findViewById(R.id.aiKeyView);
        apiSwitch = findViewById(R.id.apiSwitch);
        apiLan = findViewById(R.id.apiLan);
        apiToken = findViewById(R.id.apiToken);
        apiHint = findViewById(R.id.apiHint);
        apiNew = findViewById(R.id.apiNew);

        baseUrl.setText(Prefs.baseUrl());
        model.setText(Prefs.model());
        if (Prefs.hasKey()) {
            key.setText("saved");
            key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        relayUrl.setText(Prefs.relayUrl());
        if (!Prefs.relayKey().isEmpty()) relayKey.setText(Prefs.relayKey());

        save.setOnClickListener(v -> saveSettings());
        test.setOnClickListener(v -> runTest());

        relaySwitch.setOnCheckedChangeListener((v, on) -> {
            Prefs.setRelayUrl(relayUrl.getText().toString());
            Prefs.setRelayKey(relayKey.getText().toString());
            if (on) startService(new Intent(this, RelayService.class));
            else stopService(new Intent(this, RelayService.class));
            renderMachine();
        });
        apiSwitch.setOnCheckedChangeListener((v, on) -> {
            if (on) startService(new Intent(this, ApiService.class));
            else stopService(new Intent(this, ApiService.class));
            renderMachine();
        });
        apiLan.setOnCheckedChangeListener((v, on) -> {
            Prefs.setApiLan(on);
            if (HttpApi.running()) {
                stopService(new Intent(this, ApiService.class));
                startService(new Intent(this, ApiService.class));
            }
            renderMachine();
        });
        apiNew.setOnClickListener(v -> {
            Prefs.newApiToken();
            renderMachine();
            Toast.makeText(this, "New token. The old one stops working.", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.revoke).setOnClickListener(v -> {
            Prefs.rotateAiKey();
            stopService(new Intent(this, RelayService.class));
            relaySwitch.setChecked(false);
            aiKeyView.setText(Prefs.aiKey());
            Journal.line("relay cut off and the AI key replaced");
            Toast.makeText(this, "Cut off. The old key stops working, a new one is on screen.", Toast.LENGTH_LONG).show();
            renderMachine();
        });
    }

    /**
     * Keeps the Save button where he can reach it.
     *
     * The key is long and the keyboard covers the bottom of the page, so Save went off screen and the key only
     * saved after he closed the keyboard with system back. When the key box takes focus, the page scrolls until
     * Save is above the keyboard.
     */
    private void keepSaveInView() {
        final android.view.View save = findViewById(R.id.save);
        if (save == null) return;
        key.setOnFocusChangeListener((v, has) -> {
            if (!has) return;
            save.postDelayed(() -> {
                save.requestRectangleOnScreen(
                        new android.graphics.Rect(0, 0, save.getWidth(), save.getHeight()), false);
                Journal.line("settings: the page moved so Save is above the keyboard");
            }, 350);
        });
    }

    /** Set by the wizard when it sends him here for a key: the screen opens at the key box, not at the top. */
    static final String EXTRA_FOCUS_KEY = "focus_key";

    private void saveSettings() {
        Prefs.setBaseUrl(baseUrl.getText().toString());
        Prefs.setModel(model.getText().toString());
        String k = key.getText().toString().trim();
        if (!k.isEmpty() && !k.equals("saved")) {
            Prices.Tier declared = Prefs.billingTier();
            Prefs.setApiKey(k);
            // The owner says Free, then saves the key that Free is about. The key is new to the app, so the
            // change resets the declaration and he is asked the same question again: "it had to be said
            // twice". A declaration made on this screen stands for the key saved on this screen.
            if (declared != Prices.Tier.UNKNOWN && Prefs.billingTier() == Prices.Tier.UNKNOWN) {
                Prefs.setBillingTier(declared);
                Journal.line("kept the billing tier " + (declared == Prices.Tier.FREE ? "free" : "paid")
                        + " across the key saved on the same screen");
            }
        }
        key.setText(Prefs.hasKey() ? "saved" : "");
        Toast.makeText(this, "Saved.", Toast.LENGTH_SHORT).show();
        build();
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
            });
        }, "test").start();
    }

    private void renderMachine() {
        boolean relayOn = Relay.running();
        if (relaySwitch.isChecked() != relayOn) relaySwitch.setChecked(relayOn);
        relayHint.setText(relayOn
                ? (Relay.connected()
                    ? "Connected to " + Prefs.relayUrl().replace("https://", "")
                    : "Dialling " + Prefs.relayUrl().replace("https://", "") + (Relay.lastError().isEmpty() ? "" : " (" + Relay.lastError() + ")"))
                : "Off. On, the phone stays reachable from anywhere, on mobile data too");
        if (aiKeyView != null && !Prefs.aiKey().equals(aiKeyView.getText().toString())) aiKeyView.setText(Prefs.aiKey());

        boolean apiOn = HttpApi.running();
        if (apiSwitch.isChecked() != apiOn) apiSwitch.setChecked(apiOn);
        if (apiLan.isChecked() != Prefs.apiLan()) apiLan.setChecked(Prefs.apiLan());
        // The HyperOS tip is only for HyperOS: on a Pixel it was advice about a system that is not there.
        android.view.View hyper = findViewById(R.id.hyperosTip);
        if (hyper != null) {
            String maker = (android.os.Build.MANUFACTURER + " " + android.os.Build.BRAND).toLowerCase(java.util.Locale.US);
            boolean hyperOs = maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco");
            hyper.setVisibility(hyperOs ? android.view.View.VISIBLE : android.view.View.GONE);
        }
        apiToken.setText(Prefs.apiToken());
        String host = Prefs.apiLan() ? "the phone's Wi-Fi address" : "127.0.0.1";
        apiHint.setText(apiOn
                ? (Prefs.apiLan()
                        ? "Listening on http://" + host + ":" + Prefs.apiPort() + " for other devices on this network, with the token above"
                        : "Listening on http://" + host + ":" + Prefs.apiPort() + " for this phone only, with the token above")
                : (Prefs.apiLan()
                        ? "Off. On, another device on this network can read the screen and act, with this token"
                        : "Off. On, another app on this phone can read the screen and act, with this token"));
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void build() {
        rows.removeAllViews();
        // At the very top of the page that is actually drawn. It was added in onCreate before this method ran, and
        // removeAllViews() here wiped it, which is why the tester scrolled the whole page and found no version.
        android.widget.TextView versionLine = new android.widget.TextView(this);
        versionLine.setText("Freeslide " + Version.line());
        versionLine.setTextSize(12f);
        versionLine.setTextColor(getColor(R.color.dim));
        versionLine.setPadding(0, 0, 0, dp(8));
        versionLine.setContentDescription("Freeslide version " + Version.line());
        rows.addView(versionLine);

        // The billing tier, and the credits, at the top where he can see them. The app cannot see
        // whether his Google project has billing linked, so it asks, and it says so plainly.
        Prices.Tier tier = Prefs.billingTier();
        String tierWords = Prices.tierLine(tier);
        row("Billing tier",
                tierWords + ". " + CreditStore.describeLine(),
                tier == Prices.Tier.FREE ? "Say paid" : (tier == Prices.Tier.PAID ? "Say unknown" : "Say free"),
                () -> {
                    Prices.Tier now = Prefs.billingTier();
                    Prefs.setBillingTier(now == Prices.Tier.FREE ? Prices.Tier.PAID
                            : (now == Prices.Tier.PAID ? Prices.Tier.UNKNOWN : Prices.Tier.FREE));
                    build();
                },
                tier == Prices.Tier.FREE);

        // The tile is declared, but Android adds tiles to the shade by hand, so the shade showed no
        // Freeslide entry and nothing said whether one existed. One button asks Android to add it.
        row("Quick Settings tile",
                "One tap in the shade turns the live call on or off. Android adds it to the shade by hand,"
                        + " so this button asks Android to put it there.",
                "Add",
                () -> {
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        try {
                            android.app.StatusBarManager sbm = getSystemService(android.app.StatusBarManager.class);
                            if (sbm != null) {
                                sbm.requestAddTileService(new android.content.ComponentName(this, VoiceTile.class),
                                        "Freeslide voice",
                                        android.graphics.drawable.Icon.createWithResource(this,
                                                R.drawable.ic_launcher_foreground),
                                        getMainExecutor(), r -> Journal.line("tile: the add prompt answered " + r));
                                Journal.line("tile: asked Android to add the tile");
                                return;
                            }
                        } catch (Throwable t) {
                            Journal.line("tile: the add prompt failed: " + Crash.firstLine(t));
                        }
                    }
                    Toast.makeText(this, "Open the shade, tap the pencil, and drag Freeslide voice in.",
                            Toast.LENGTH_LONG).show();
                    Journal.line("tile: this Android has no add prompt, so the shade is edited by hand");
                },
                true);

        // The messages say "Turn paid on in settings", so the switch has to be here. Off by default.
        boolean paid = Prefs.paidEnabled();
        row("Paid requests",
                paid ? "on. Paid models can run and spend money, up to "
                        + Prices.capPerMonth(Prefs.paidCapCents()) + " dollars a month"
                        : "off. Nothing that costs money is sent",
                paid ? "Turn off" : "Turn on",
                () -> {
                    boolean on = !Prefs.paidEnabled();
                    Prefs.setPaidEnabled(on);
                    Credits ledger = CreditStore.get();
                    if (ledger != null) ledger.setPaid(on);
                    build();
                },
                !paid);

        // Everything the ledger can say about itself, in one block he can copy and send on. It is here
        // because "not readable" on its own is not a diagnosis: it does not say which file, which step
        // or which path, and without that the only thing left to do is guess.
        // How long the cursor takes to reach a control. It changes that delay and nothing else: the
        // gesture path, the safety gate and the verification are the same at every speed.
        // A way in to the model sheet from Settings: the tester looked here for it and found nothing, and the Logs
        // chip that used to look like the way in did nothing at all.
        row("Models",
                (Prefs.model() == null || Prefs.model().isEmpty() ? "the default" : Prefs.model())
                        + " · " + ModelSheet.header(),
                "Open",
                () -> {
                    Intent i = new Intent(this, MainActivity.class);
                    i.putExtra("show_models", true);
                    startActivity(i);
                },
                true);

        row("Action speed",
                Speeds.line(Prefs.actionSpeed()),
                Speeds.label(Speeds.next(Prefs.actionSpeed())),
                () -> {
                    Prefs.setActionSpeed(Speeds.next(Prefs.actionSpeed()));
                    Journal.line("settings: action speed is now " + Speeds.label(Prefs.actionSpeed()));
                    build();
                },
                true);

        if (Prefs.diagnostics()) {
        row("Credit ledger diagnostic",
                CreditStore.diagnose(),
                "Copy",
                () -> {
                    try {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Freeslide ledger",
                                    CreditStore.diagnose()));
                            Journal.line("settings: the ledger diagnostic was copied");
                        }
                    } catch (Throwable t) {
                        Journal.line("settings: the diagnostic could not be copied: " + t.getClass().getSimpleName());
                    }
                },
                CreditStore.get() != null);

        row("Diagnostics",
                "On. The ledger card above is here only while this is on, and seven taps on the version line"
                        + " at the bottom of this screen turn it back on.",
                "Turn off",
                () -> {
                    Prefs.setDiagnostics(false);
                    Journal.line("settings: diagnostics turned off from its own row");
                    build();
                },
                true);
        }

        // Only when the ledger is refused: an explicit way out that keeps the old files. Nothing here
        // runs by itself, so the fail-closed rule is intact and the reset is his decision, not a guess.
        if (CreditStore.get() == null) {
            row("Repair the credit ledger",
                    "The ledger could not be read. This keeps a copy of both files and starts a fresh"
                            + " balance, the same one a new install gets. Nothing is deleted.",
                    "Repair",
                    () -> {
                        boolean ok = CreditStore.repair();
                        Journal.line("settings: the ledger repair " + (ok ? "worked" : "did not work"));
                        build();
                    },
                    false);
        }

        // Before a key is used, what Google does with what is sent. This is a disclosure, not advice.
        row("What Google does with what is sent",
                "Free tier: Google says prompts and responses are used to improve its products, and reviewers may read them."
                        + " Paid tier: they are not used to improve products, except for unpaid quota in the EEA, Switzerland and the UK."
                        + " A project with billing linked is a Paid Service under Google's terms even when the price list shows a free tier.",
                null, null, true);

        boolean screen = Setup.screenOn(this) && Screen.I != null;
        row("Screen control",
                screen ? "on. The app can read the screen and tap"
                        : "off. Turn it on once. If Android will not let you, open App info, the three dot menu, Allow restricted settings",
                screen ? null : "Turn on",
                () -> Setup.openScreen(this),
                screen);

        boolean notif = Setup.notificationsOn(this);
        row("Notifications",
                notif ? "on. The app can read your last notifications"
                        : "off. Only needed for tasks that ask about them",
                notif ? null : "Turn on",
                () -> Setup.openNotifications(this),
                notif);

        boolean battery = Setup.batteryFree(this);
        row("Battery",
                battery ? "unrestricted. The system will not freeze a run"
                        : "not unrestricted. Long tasks can be killed in the background",
                battery ? null : "Allow",
                () -> Setup.askBattery(this),
                battery);

        boolean clean = Prefs.clean();
        row("Clean",
                clean ? "on. The bar folds to a dot while it works" : "off. The bar stays on screen while it works",
                clean ? "Turn off" : "Turn on",
                () -> {
                    Prefs.setClean(!Prefs.clean());
                    Journal.line("clean mode: " + (Prefs.clean() ? "on" : "off") + " from the settings list");
                    build();
                },
                true);

        row("Provider",
                Prefs.providerLabel() + ". Gemini is what the app is built around: voice, the search and the free model chain. "
                        + "OpenRouter or any OpenAI-compatible address works for chat and tasks with its own key",
                "Change", () -> askProvider(), true);

        boolean key = Prefs.hasKey();
        row(Prefs.providerLabel() + " key",
                key ? "saved on this phone, encrypted with the Android keystore"
                        : "not set. The key box is further down; paste it there, then Save",
                null, null, key);

        int cap = Prefs.maxSteps();
        row("Runaway ceiling",
                cap == 0
                        ? "off. A task runs until it is done, or stops itself for making no progress. Stop is the brake"
                        : cap + " steps, a guard only. Tasks usually stop earlier, on their own. Each step is one model call",
                "Change", () -> askCeiling(), true);

        boolean dec = Prefs.decider();
        row("Second opinion",
                dec
                        ? "on. One small extra call per step: is it done, is this risky, has it gone off track. It doubles the requests a task makes"
                        : "off. One request per step. On, it adds a small one that can end a task that forgets to finish",
                "Change", () -> {
                    Prefs.setDecider(!Prefs.decider());
                    build();
                }, dec);

        boolean askGo = Prefs.askGo();
        row("Plan before it starts",
                askGo
                        ? "on. You send a task, it answers with what it will do and its plan, and it touches nothing until you say go"
                        : "off. A task starts the moment you press Start, with no plan shown first",
                "Change", () -> {
                    Prefs.setAskGo(!Prefs.askGo());
                    build();
                }, askGo);

        row("App info",
                "Autostart and battery live here on HyperOS. Turn Autostart on.",
                "Open", () -> Setup.openAppInfo(this), true);

        row("Screen on",
                "A task needs the screen on and unlocked. Locking the phone stops it.",
                null, null, true);
    }

    private void askProvider() {
        final String[] names = {"Gemini (default)", "OpenRouter", "Custom OpenAI-compatible"};
        final String[] ids = {Prefs.PROVIDER_GEMINI, Prefs.PROVIDER_OPENROUTER, Prefs.PROVIDER_CUSTOM};
        int current = 0;
        for (int i = 0; i < ids.length; i++) if (ids[i].equals(Prefs.provider())) current = i;
        new android.app.AlertDialog.Builder(this)
                .setTitle("Provider")
                .setSingleChoiceItems(names, current, (d, which) -> {
                    Prefs.setProvider(ids[which]);
                    if (ids[which].equals(Prefs.PROVIDER_CUSTOM)) {
                        Toast.makeText(this, "Set the base URL and model in the boxes above, then the key, then Save.",
                                Toast.LENGTH_LONG).show();
                    } else if (ids[which].equals(Prefs.PROVIDER_OPENROUTER)) {
                        Toast.makeText(this, "OpenRouter: paste an OpenRouter key, not a Google one. Free models end in :free; "
                                + "the model box starts at " + Prefs.OR_MODEL + " and can be changed.",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Gemini: voice, search and the free model chain all work here.",
                                Toast.LENGTH_SHORT).show();
                    }
                    baseUrl.setText(Prefs.baseUrl());
                    model.setText(Prefs.model());
                    key.setText(Prefs.hasKey() ? "saved" : "");
                    d.dismiss();
                    build();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void askCeiling() {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(Prefs.maxSteps()));
        in.setHint("0 turns it off");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Runaway ceiling")
                .setMessage("A task stops on its own when it makes no progress: the same screen for three steps, or "
                        + "three actions that change nothing. This number is the guard on top of that. 0 removes it. Each "
                        + "step is one model call, so a long run spends your daily allowance.")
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
