package com.freeslide;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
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

    private static final int REQ_MIC = 7;
    /** What the microphone was asked for: 0 nothing, 1 voice, 2 speak. */
    private int micFor = 0;
    private static final int REQ_NOTIFY = 8;

    private EditText goal;
    private Button stop, setupBtn;
    private Button setupTierFree, setupTierPaid;
    private LinearLayout setupTier;
    /** The question a run is waiting on, in the app, so a tap in the shade can answer it. */
    /** True while the app is in front. A question waiting here can be answered here, so it must not be ended. */
    public static volatile boolean open = false;

    private LinearLayout askCard;
    private TextView askCardText;
    /** The note from a run that died with the process, kept so Resume can carry it on. */
    private Checkpoint.Saved interrupted;
    private boolean recovered;
    private android.widget.ImageButton clearGoal;
    private android.widget.ImageButton send, mic, live;
    private TextView chip, setupWarn, chatTitle;
    private LinearLayout setupCard, chatList, drawerChats, taskCard;
    private TextView jumpLatest;
    private android.widget.ScrollView chatScroll;
    private View drawer, scrim;
    private String chatLines = "";
    private boolean drawerOpen = false;
    /** The task card's two buttons, made once so a re-render cannot eat a tap on them. */
    private Button cardPause;
    private Button cardStop;
    /** The row that holds them. Kept with the buttons: a kept button cannot be added to a new row. */
    private LinearLayout cardRow;
    /** What the drawer showed when it was last built, so a journal line does not rebuild it under a finger. */
    private String drawerSignature = "";
    private boolean thinking = false;

    private final Runnable refresh = this::render;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean pendingStart = false;
    private boolean notifyAsked = false;
    private boolean awaitingBattery = false;
    /** The last question that was answered, so Regenerate can ask it again without running anything. */
    private String lastQuestion = "";
    private String lastQuery = "";
    /** The bubble the answer is being written into while it streams, or null when nothing streams. */
    private TextView liveAnswer;
    /** Set by the Stop chip while an answer is being written. */
    private volatile boolean stopAnswer = false;
    private String pendingGoal = "";
    private String pendingChat = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Journal.line("freeslide " + Version.line() + " starting on " + android.os.Build.MODEL
                + ", Android " + android.os.Build.VERSION.RELEASE);
        Chats.init(this);
        Lessons.init(this);
        Crash.install(this);
        setContentView(R.layout.activity_main);
        applyInsets(findViewById(R.id.content));
        applyInsets(findViewById(R.id.drawer));

        goal = findViewById(R.id.goal);
        send = findViewById(R.id.send);
        chatList = findViewById(R.id.chatList);
        chatScroll = findViewById(R.id.chatScroll);
        drawerChats = findViewById(R.id.drawerChats);
        drawer = findViewById(R.id.drawer);
        scrim = findViewById(R.id.scrim);
        chatTitle = findViewById(R.id.chatTitle);
        stop = findViewById(R.id.stop);
        mic = findViewById(R.id.mic);
        live = findViewById(R.id.live);
        live.setOnClickListener(v -> SessionActivity.open(this));
        setupBtn = findViewById(R.id.setupBtn);
        chip = findViewById(R.id.chip);
        chatTitle.setOnClickListener(v -> showModelSheet());
        // The chip is the thing a person taps: it carries the run's state and sits beside the title. On a device the
        // Logs chip did nothing and the title was the only way in, which is not a way in at all when the sheet is the
        // only place a model can be chosen.
        chip.setOnClickListener(v -> showModelSheet());
        setupWarn = findViewById(R.id.setupWarn);
        ensureJumpButton();
        setupCard = findViewById(R.id.setupCard);
        setupTier = findViewById(R.id.setupTier);
        setupTierFree = findViewById(R.id.setupTierFree);
        setupTierPaid = findViewById(R.id.setupTierPaid);
        android.widget.TextView ask = findViewById(R.id.setupTierAsk);
        if (ask != null) ask.setText(HomeCard.askText());
        // The tier question has its own two buttons, on the card, on a fresh install, with no wizard in
        // between. It used to sit inside the setup button, whose label belongs to screen control, so on a
        // fresh install it was never on the screen at all.
        if (setupTierFree != null) setupTierFree.setOnClickListener(v -> sayTier(Prices.Tier.FREE));
        if (setupTierPaid != null) setupTierPaid.setOnClickListener(v -> sayTier(Prices.Tier.PAID));
        // The task card lives just above the setup card, in the same column as the input.
        taskCard = new LinearLayout(this);
        taskCard.setOrientation(LinearLayout.VERTICAL);
        taskCard.setBackgroundResource(R.drawable.bg_card);
        int tp = dp(12);
        taskCard.setPadding(tp, tp, tp, tp);
        taskCard.setVisibility(View.GONE);
        if (setupCard != null && setupCard.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) setupCard.getParent();
            int at = parent.indexOfChild(setupCard);
            parent.addView(taskCard, at);
        }

        drawer.post(() -> {
            int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.84f);
            android.view.ViewGroup.LayoutParams lp = drawer.getLayoutParams();
            lp.width = w;
            drawer.setLayoutParams(lp);
            drawer.setTranslationX(-w - 40);
        });
        findViewById(R.id.menu).setOnClickListener(v -> openDrawer(true));
        clearGoal = findViewById(R.id.clearGoal);
        if (clearGoal != null) {
            clearGoal.setOnClickListener(v -> {
                goal.setText("");
                Journal.line("input: cleared by hand");
                updateInputs();
            });
        }
        scrim.setOnClickListener(v -> openDrawer(false));
        // The drag-up: it arms only when the chat is at the bottom, draws a ring as it is pulled, and
        // starts a new chat past the threshold. While a task runs it does nothing, and the top bar and
        // the drawer still start one.
        final NewChatPull pull = new NewChatPull();
        final PullRing ring = new PullRing(this);
        android.widget.FrameLayout.LayoutParams ringLp =
                new android.widget.FrameLayout.LayoutParams(dp(56), dp(56));
        ringLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        ringLp.bottomMargin = dp(120);
        ring.setLayoutParams(ringLp);
        ring.setVisibility(View.GONE);
        ((android.view.ViewGroup) findViewById(R.id.root)).addView(ring);
        chatScroll.setOnTouchListener(new View.OnTouchListener() {
            float downY = 0f;
            float downRawY = 0f;
            float edgeDownX = -1f;
            float edgeDownY = 0f;
            boolean edgeDone = false;

            /** The drawer is reachable from the body of the screen: a heads-up card can cover the menu button. */
            private void edge(android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        edgeDownX = e.getRawX();
                        edgeDownY = e.getRawY();
                        edgeDone = false;
                        break;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        if (edgeDone || edgeDownX < 0f) break;
                        float dx = e.getRawX() - edgeDownX;
                        float dy = e.getRawY() - edgeDownY;
                        if (!drawerOpen && EdgeSwipe.opensDrawer(dx, dy, dp(96))) {
                            edgeDone = true;
                            Journal.line("drawer: opened by a sideways swipe in the chat");
                            openDrawer(true);
                        }
                        break;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL: {
                        if (drawerOpen && edgeDownX >= 0f && !edgeDone) {
                            float dx = e.getRawX() - edgeDownX;
                            float dy = e.getRawY() - edgeDownY;
                            if (EdgeSwipe.closesDrawer(dx, dy, dp(56))) {
                                Journal.line("drawer: closed by a swipe left");
                                openDrawer(false);
                            }
                        }
                        edgeDownX = -1f;
                        break;
                    }
                    default:
                        break;
                }
            }

            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                edge(e);
                boolean atBottom = !chatScroll.canScrollVertically(1);
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downRawY = e.getRawY();
                        downY = e.getRawY();
                        boolean busyNow = Journal.state == Journal.State.RUNNING
                                || Journal.state == Journal.State.WAITING;
                        pull.disabled(busyNow);
                        pull.down(atBottom);
                        ring.setVisibility(pull.armed() ? View.VISIBLE : View.GONE);
                        // The ring is drawn where the finger is, not in a fixed place.
                        ring.setTranslationX(e.getX() - ring.getWidth() / 2f);
                        ring.setTranslationY(e.getY() - ring.getHeight());
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - downY;
                        boolean crossed = pull.move(dy / getResources().getDisplayMetrics().density, 1);
                        if (pull.showing()) {
                            ring.setVisibility(View.VISIBLE);
                            ring.set(pull.progress(), pull.past());
                        } else {
                            ring.setVisibility(View.GONE);
                        }
                        if (crossed) {
                            ring.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        }
                        return false;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL: {
                        boolean commit = e.getActionMasked() == android.view.MotionEvent.ACTION_UP && pull.released();
                        ring.setVisibility(View.GONE);
                        if (commit) {
                            Chats.newChat();
                            render();
                        }
                        return false;
                    }
                    default:
                        return false;
                }
            }
        });

        findViewById(R.id.newChat).setOnClickListener(v -> {
            Chats.newChat();
            openDrawer(false);
            render();
        });
        findViewById(R.id.menuLogs).setOnClickListener(v -> {
            openDrawer(false);
            startActivity(new Intent(this, LogsActivity.class));
        });
        findViewById(R.id.menuMemory).setOnClickListener(v -> {
            openDrawer(false);
            startActivity(new Intent(this, MemoryActivity.class));
        });
        findViewById(R.id.menuSettings).setOnClickListener(v -> {
            openDrawer(false);
            startActivity(new Intent(this, SetupActivity.class));
        });

        // One input, one button. It talks to a running task, or starts a new one.
        send.setOnClickListener(v -> {
            String t = goal.getText().toString().trim();
            if (t.isEmpty()) return;
            final String open = Chats.openId();
            final String run = Runner.runningChat();
            if (run != null && !run.isEmpty() && !run.equals(open)) {
                // One task at a time, and it stays in its own chat.
                Chats.add(open, "agent", "A task is still running in another chat. Stop it first, then send this here.");
                goal.setText("");
                render();
                return;
            }
            if (isJustFinished(open, t)) {
                Chats.add(open, "agent", "That task finished a moment ago: " + Runner.lastDoneOutcome
                        + ". If you want it again, say what should be different this time.");
                goal.setText("");
                render();
                return;
            }
            goal.setText("");
            boolean busy = Runner.running || Journal.state == Journal.State.RUNNING
                    || Journal.state == Journal.State.WAITING || Journal.state == Journal.State.PAUSED;
            Journal.said(open, "You: " + t);
            if (busy) {
                Runner.tell(t);
            } else if (smallTalk(t)) {
                Chats.add(open, "agent", smallTalkReply(t));
                Journal.setState(Journal.State.IDLE, "ready");
            } else {
                think(open, t);
            }
        });
        stop.setOnClickListener(v -> SessionService.stop(this));
        // The pill follows the real state: nothing typed offers the microphone and the live call, text
        // offers send, and a running task always keeps Stop reachable beside them.
        goal.addTextChangedListener(new android.text.TextWatcher() {
            // (the clear control follows the field: visible only when there is something to clear)
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                if (clearGoal != null) {
                    clearGoal.setVisibility(e != null && e.length() > 0 ? View.VISIBLE : View.GONE);
                }
                updateInputs();
            }
        });
        send.setContentDescription("Send the goal");
        stop.setContentDescription("Stop the task");
        mic.setContentDescription("Speak your goal");
        live.setContentDescription("Start a live call");
        findViewById(R.id.menu).setContentDescription("Open the menu");
        View recap = findViewById(R.id.menuRecap);
        if (recap != null) {
            recap.setContentDescription("Recap of what this phone has done");
            recap.setOnClickListener(v -> {
                openDrawer(false);
                startActivityForResult(new Intent(this, RecapActivity.class), 7001);
            });
        }
        findViewById(R.id.newChat).setContentDescription("New chat");
        updateInputs();
        mic.setOnClickListener(v -> talk());
        View.OnClickListener openSetup = v -> startActivity(new Intent(this, SetupActivity.class));
        setupBtn.setOnClickListener(v -> {
            // This button is the setup and screen-control path only. The tier question has its own two
            // buttons on the card, so this label and this action can never disagree.
            int sc = Setup.state(this);
            if (sc != Setup.LIVE || !Prefs.hasKey()) {
                // One page at a time, each with the one thing to do and a test that says pass or fail.
                SetupWizardActivity.open(this);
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
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        }
        askCard = new LinearLayout(this);
        askCard.setOrientation(LinearLayout.VERTICAL);
        askCard.setPadding(dp(14), dp(10), dp(14), dp(10));
        askCard.setBackgroundResource(R.drawable.bg_card);
        askCardText = new TextView(this);
        askCardText.setTextSize(14f);
        askCardText.setTextColor(getColor(R.color.text));
        askCard.addView(askCardText);
        LinearLayout askRow = new LinearLayout(this);
        askRow.setOrientation(LinearLayout.HORIZONTAL);
        Button askYes = new Button(this);
        askYes.setText("Allow once");
        askYes.setContentDescription("Allow this action once");
        askYes.setOnClickListener(v -> {
            Journal.line("ask: the owner answered in the app: allow once");
            Overlay.answerAsk(true);
            render();
        });
        Button askNo = new Button(this);
        askNo.setText("Deny");
        askNo.setContentDescription("Deny this action");
        askNo.setOnClickListener(v -> {
            Journal.line("ask: the owner answered in the app: deny");
            Overlay.answerAsk(false);
            render();
        });
        askRow.addView(askYes);
        askRow.addView(askNo);
        askCard.addView(askRow);
        askCard.setVisibility(View.GONE);
        // At the top, above the chat: a question that waits for an answer belongs where it is seen first.
        ((android.view.ViewGroup) findViewById(R.id.root)).addView(askCard, 0);
        render();
        recover();
    }

    /**
     * The switch and the service, compared every time the app comes back to the front.
     *
     * The card used to show whatever was true when the service last connected: the owner switched screen control off
     * in Android and the app went on saying "switch: on, running: yes", which is the dangerous direction to be wrong
     * in. One settings read is cheap, so it is done here and the card is corrected either way.
     */
    private void recheckScreenControl() {
        try {
            boolean listed = Setup.screenOn(this);
            boolean running = Screen.I != null;
            if (listed == running) return;
            Journal.line("screen control: Android's list says " + (listed ? "on" : "off")
                    + " and the service is " + (running ? "running" : "not running"));
            android.widget.TextView warn = findViewById(R.id.setupWarn);
            android.view.View card = findViewById(R.id.setupCard);
            if (warn != null && card != null) {
                warn.setText(Setup.explain(this));
                card.setVisibility(android.view.View.VISIBLE);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        open = true;
        Journal.addListener(refresh);
        recheckScreenControl();
        // A question waiting while the app is open belongs to the app's own buttons, not to the overlay drawn over them.
        if (Overlay.asking()) Overlay.stepAsideForApp();
        // Settings has a Models row; it opens this screen with the sheet asked for, so a model can be chosen without
        // hunting for the header chip.
        try {
            if (getIntent() != null && getIntent().getBooleanExtra("show_models", false)) {
                getIntent().removeExtra("show_models");
                chatTitle.post(this::showModelSheet);
            }
        } catch (Throwable ignored) {
        }
        // Coming back from a sleep or a lock, Android may have taken the screen control away. The app
        // says so in plain words and puts the fix one tap away, instead of quietly failing every step.
        if (Screen.I == null && Prefs.hasKey() && !Prefs.clean()) {
            Journal.line("screen control is off after coming back to the app");
            Toast.makeText(this, "Screen control is off. Tap Settings, then Freeslide screen control, to turn it on.",
                    Toast.LENGTH_LONG).show();
            final android.widget.TextView warn = findViewById(R.id.setupWarn);
            final android.view.View card = findViewById(R.id.setupCard);
            final android.widget.Button fix = findViewById(R.id.setupBtn);
            if (warn != null && card != null) {
                // Which of the two it is, said plainly: Android's own switch is off, or it is on and Android has not
                // started the service. "Turn it on" without saying which is what left the owner guessing on a phone
                // where a sideloaded app's accessibility is switched off by the system on some restarts.
                boolean listed = Setup.screenOn(this);
                // One text for every surface that says this: Setup.recovery. A second copy here is how the card
                // and the wizard came to say different things about the same switch.
                warn.setText(Setup.recovery(this));
                card.setVisibility(android.view.View.VISIBLE);
                if (fix != null) {
                    fix.setText("Turn screen control back on");
                    fix.setOnClickListener(v -> {
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Throwable ignored) {
                        }
                    });
                }
            }
        }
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
        open = false;
        Journal.removeListener(refresh);
        super.onPause();
    }

    /** The drawer, the way ChatGPT does it: chats, then Logs and Settings as their own screens. */
    private void openDrawer(boolean open) {
        drawerOpen = open;
        if (open) {
            renderChats();
            scrim.setVisibility(View.VISIBLE);
            drawer.animate().translationX(0f).setDuration(Motion.MOVE).start();
        } else {
            drawer.animate().translationX(-drawer.getWidth() - 40).setDuration(Motion.MOVE).start();
            scrim.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 7001 && result == RESULT_OK && data != null) {
            String s = data.getStringExtra("suggestion");
            if (s != null && !s.trim().isEmpty()) {
                goal.setText(s);
                goal.setSelection(s.length());
                updateInputs();
            }
        }
    }

    /** The model sheet while it is up, so the back key can close it whatever the dialog does with the key. */
    private android.app.Dialog modelSheet;

    @Override
    public void onBackPressed() {
        if (modelSheet != null && modelSheet.isShowing()) {
            modelSheet.dismiss();
            modelSheet = null;
            return;
        }
        if (drawerOpen) {
            openDrawer(false);
            return;
        }
        super.onBackPressed();
    }

    private void begin(String chatId, String g) {
        // The same question as in think(), for the task path: a working key with no declared tier used to end a
        // task with "Nothing was sent. Open Settings, find Billing tier", which reads as a broken app.
        if (Prefs.hasKey() && Prefs.billingTier() == Prices.Tier.UNKNOWN) {
            askTier(chatId, g);
            return;
        }
        // A phone task keeps the agent's own retry rules: the answer deadline is not for it.
        Model.deadline = 0;
        pendingChat = chatId;
        if (Journal.state == Journal.State.PAUSED && Runner.current() != null) {
            SessionService.resume(this);
            return;
        }
        if (g.isEmpty()) return;
        if (!Prefs.hasKey()) {
            Toast.makeText(this, "Add a model key in Settings first.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        if (!Setup.screenOn(this)) {
            // Only when it is really off. The setup screen says so in one line.
            // Said in the chat as well as on the setup screen: after a relaunch the service can come back off, and a
            // toast that disappears leaves the owner with a goal that never ran and no reason why.
            Journal.setState(Journal.State.IDLE, "Screen control is off. Turn it on once, then send again.");
            Chats.add(chatId, "agent", "Android has screen control switched off for FreeSlide right now, so I cannot "
                    + "touch anything. The switch is in Settings, Accessibility, FreeSlide. Turn it on and send that "
                    + "again; I have kept what you asked for.");
            Journal.line("setup: the goal was kept because screen control is off");
            render();
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(goal.getWindowToken(), 0);
        // The note goes down the moment he sends, before a permission check, a service start or a model call:
        // a kill at nine seconds used to leave nothing to recover because the note was written later.
        try {
            CheckpointStore.write(new Checkpoint.Saved(Checkpoint.VERSION, Chats.openId(), g, "", "", "", "", 0,
                    System.currentTimeMillis()));
            Journal.line("checkpoint: the note went down when he sent, before anything else ran");
        } catch (Throwable t) {
            Journal.line("checkpoint: the note could not be written at send: " + Crash.firstLine(t));
        }
        pendingGoal = g;
        permissionsThenStart();
    }

    /**
     * Keeps the input above the navigation bar and above the keyboard. Android 15 and 16 draw the app
     * behind both, so the padding has to come from the insets, not from the window.
     */
    static void applyInsets(final View root) {
        // One implementation for every screen: the shared helper does the work.
        Insets.apply(root);
        if (root == null) return;
        // From Android 15 the app is drawn behind the bars whether it asks or not. Below that the
        // window already fits them, and adding the insets again would leave a gap.
        if (Build.VERSION.SDK_INT < 35) return;
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return insets;
        });
        root.requestApplyInsets();
    }

    /** One word or a couple of words that only greet. No model call, no task. */
    private static boolean smallTalk(String text) {
        String t = text.toLowerCase(Locale.US).replaceAll("[^\\p{L}\\p{N} ]", " ").trim();
        if (t.isEmpty()) return false;
        String[] words = t.split("\\s+");
        if (words.length > 5) return false;
        String[] ok = {"hi", "hii", "hey", "heyy", "hello", "hola", "yo", "sup", "salam", "salaam",
                "good", "morning", "evening", "afternoon", "night", "thanks", "thank", "you", "thx",
                "ok", "okay", "k", "cool", "nice", "how", "are", "is", "it", "going", "whats", "up",
                "bro", "buddy", "man", "bye", "see", "ya", "later", "the", "there", "and", "so",
                "اهلا", "مرحبا", "السلام", "عليكم", "ازيك", "عامل", "ايه", "شكرا", "تمام", "صباح", "مساء", "الخير", "نور"};
        for (String w : words) {
            boolean found = false;
            for (String a : ok) {
                if (a.equals(w)) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    private static String smallTalkReply(String text) {
        String t = text.toLowerCase(Locale.US);
        if (t.contains("thank") || t.contains("شكرا") || t.contains("thx")) return "Any time.";
        return "Hi. Tell me what to do on the phone and I will do it.";
    }

    /** The same task, in the same chat, right after it finished. */
    private boolean isJustFinished(String chatId, String goal) {
        if (Runner.lastDoneAt == 0) return false;
        if (System.currentTimeMillis() - Runner.lastDoneAt > 5 * 60 * 1000L) return false;
        if (!chatId.equals(Runner.lastDoneChat)) return false;
        return goal.trim().equalsIgnoreCase(Runner.lastDoneGoal == null ? "" : Runner.lastDoneGoal.trim());
    }

    /** A question about messages or notifications gets the phone's own notifications in front of it. */
    private static boolean wantsNotifications(String t) {
        String l = t.toLowerCase(Locale.US);
        return l.contains("message") || l.contains("notif") || l.contains("unread") || l.contains("check")
                || l.contains("رسالة") || l.contains("اشعار") || l.contains("إشعار") || l.contains("رسايل");
    }

    /** Asks the model whether this is a task or just talk, so a greeting never becomes a run. */
    private void think(final String chatId, final String t) {
        // A fresh install has no billing tier, and an unknown tier sends nothing: the owner asked a question
        // and saw "Nothing was sent. Open Settings, find Billing tier". Asking him here, where he asked, makes
        // it one tap and the request carries on by itself.
        if (Prefs.hasKey() && Prefs.billingTier() == Prices.Tier.UNKNOWN) {
            askTier(chatId, t);
            return;
        }
        // One deadline for the whole answer: the deciding call, the search and the writing all read it.
        Model.deadline = System.currentTimeMillis() + Deadline.ANSWER_MS;
        Journal.setState(Journal.State.IDLE, "reading that");
        // The send is on the record before anything goes out. The run clears this journal when it starts, so without
        // this a goal that took forty seconds to be read as a task left no line at all, and a dialog that was in front
        // while it was read looked like the app doing nothing. The run writes this as its first line.
        String askingNow = "";
        try {
            askingNow = Runner.permissionInFront(java.util.Collections.<String>emptyList(), "");
        } catch (Throwable ignored) {
        }
        Journal.beforeRun = "the goal was sent and read as a task or a question"
                + (askingNow.isEmpty() ? "" : " while " + askingNow + " was in front");
        if (!askingNow.isEmpty()) {
            Journal.line("permission: " + askingNow + " is being asked for while the goal is read");
            Journal.setState(Journal.State.WAITING, Permission.say(askingNow));
        }
        render();
        new Thread(() -> {
            String f = Device.facts(MainActivity.this);
            if (wantsNotifications(t)) {
                Journal.line("notifications: the listener has seen " + NotifSvc.seen()
                        + " since this process started, access " + (NotifSvc.ready() ? "on" : "off"));
                f += NotifSvc.ready()
                        ? "\nrecent notifications:\n" + NotifSvc.digest(6)
                        : "\nnotification access is off, so notifications cannot be read right now.";
            }
            final Model.Ask a = Model.triage(t, f, recentLines(chatId));
            if ("search".equals(a.kind)) {
                runOnUiThread(() -> Journal.setState(Journal.State.IDLE, "looking it up"));
                answerQuestion(chatId, t, a.query);
                return;
            }
            runOnUiThread(() -> {
                if ("task".equals(a.kind)) {
                    // His exact words are the goal. The sorted goal is only a hint for the model.
                    begin(chatId, t);
                } else {
                    String said = a.reply.isEmpty() ? "Yes?" : a.reply;
                    // What it cost, and on what basis, under a direct answer as well as a searched one.
                    if (Model.lastSettle != null && !Model.lastSettle.isEmpty()) {
                        said = said + "\n\n" + (Model.lastModel.isEmpty() ? "" : Model.lastModel + "  \u00b7  ")
                                + Model.lastSettle;
                    }
                    Chats.add(chatId, "agent", said);
                    scrollToNewest();
                    Journal.setState(Journal.State.IDLE, "ready");
                    render();
                }
            });
        }, "triage").start();
    }

    /**
     * Which project this key belongs to, asked in the chat with two buttons.
     *
     * Nothing is sent while the tier is unknown, which is right: the tier decides what may be called. What was
     * wrong was where the answer lived, three screens away in Settings, so a first question looked like it had
     * done nothing at all.
     */
    private void askTier(final String chatId, final String pending) {
        Journal.setState(Journal.State.IDLE, "which project is this key");
        Chats.add(chatId, "agent", "Before I can send anything I need to know which project this key belongs to. "
                + "Your key is either on Google's free tier or on a paid one. Which is it?");
        render();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(6));
        Button free = new Button(this);
        free.setText("My key is Free");
        free.setAllCaps(false);
        free.setOnClickListener(v -> {
            Prefs.setBillingTier(Prices.Tier.FREE);
            Chats.add(chatId, "owner", "My key is Free");
            row.setVisibility(View.GONE);
            render();
            if (pending != null && !pending.trim().isEmpty()) think(chatId, pending);
        });
        Button paid = new Button(this);
        paid.setText("My key is Paid");
        paid.setAllCaps(false);
        paid.setOnClickListener(v -> {
            Prefs.setBillingTier(Prices.Tier.PAID);
            Chats.add(chatId, "owner", "My key is Paid");
            // Declaring Paid while paid requests are switched off is a different state, and it says so rather than
            // answering nothing: the tier is his, the switch is his, and the app does not turn one into the other.
            if (!Prefs.paidEnabled()) {
                Chats.add(chatId, "agent", "That is recorded. Paid requests are switched off in Settings, so only free "
                        + "models will run until you turn that on. Nothing about your credits or limits has changed.");
            }
            row.setVisibility(View.GONE);
            render();
            if (pending != null && !pending.trim().isEmpty()) think(chatId, pending);
        });
        row.addView(free);
        row.addView(paid);
        chatList.addView(row);
        scrollToNewest();
        render();
    }

    /** The answer as it arrives: one bubble that grows, and the final message replaces it. */
    private void showLiveAnswer(String soFar) {
        if (liveAnswer == null) {
            liveAnswer = new TextView(this);
            liveAnswer.setTextSize(14f);
            liveAnswer.setTextColor(getColor(R.color.text));
            liveAnswer.setBackgroundResource(R.drawable.bg_bubble);
            int p = dp(11);
            liveAnswer.setPadding(p, p, p, p);
            liveAnswer.setLineSpacing(dp(3), 1f);
            liveAnswer.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.86f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.START;
            lp.topMargin = dp(7);
            chatList.addView(liveAnswer, lp);
            TextView stopNow = new TextView(this);
            stopNow.setText("Stop");
            stopNow.setContentDescription("Stop this answer");
            stopNow.setTextSize(12f);
            stopNow.setTextColor(getColor(R.color.danger));
            stopNow.setBackgroundResource(R.drawable.bg_chip);
            int sp = dp(10);
            stopNow.setPadding(sp, sp / 2, sp, sp / 2);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.gravity = Gravity.START;
            slp.topMargin = dp(4);
            stopNow.setOnClickListener(v -> {
                stopAnswer = true;
                Journal.line("answer: stopped by the owner");
                clearLiveAnswer();
                render();
            });
            chatList.addView(stopNow, slp);
            liveStop = stopNow;
        }
        Markup.Rendered rich = Markup.render(soFar);
        android.text.SpannableStringBuilder drawn = new android.text.SpannableStringBuilder(rich.text);
        boolean links = false;
        for (Markup.Span sp : rich.spans) {
            if (sp.end <= sp.start) continue;
            if (sp.kind == Markup.BOLD) {
                drawn.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        sp.start, sp.end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (sp.kind == Markup.LINK) {
                links = true;
                drawn.setSpan(new android.text.style.URLSpan(sp.url), sp.start, sp.end,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        liveAnswer.setText(drawn);
        if (links) liveAnswer.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        if (Markup.isRtl(rich.text)) liveAnswer.setTextDirection(View.TEXT_DIRECTION_RTL);
        if (chatScroll != null) chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    /** Takes the streaming bubble away: what is stored is the finished answer, never the half of it. */
    private TextView liveStop;

    private void clearLiveAnswer() {
        if (liveAnswer != null && chatList != null) chatList.removeView(liveAnswer);
        if (liveStop != null && chatList != null) chatList.removeView(liveStop);
        liveAnswer = null;
        liveStop = null;
    }

    /** The last ten messages of this chat as real turns, for a follow-up to mean what he meant. */
    private String historyFor(String chatId) {
        List<Chats.Msg> msgs = Chats.last(chatId, 10);
        StringBuilder sb = new StringBuilder();
        for (Chats.Msg m : msgs) {
            if (m == null || m.text == null || m.text.trim().isEmpty()) continue;
            sb.append("you".equals(m.who) ? "owner: " : "you: ").append(m.text.trim()).append('\n');
        }
        String out = sb.toString().trim();
        return out.length() > 4000 ? out.substring(out.length() - 4000) : out;
    }

    /** The last few lines of a chat, for the model to resolve what "it" means, nothing more. */
    private String recentLines(String chatId) {
        List<Chats.Msg> msgs = Chats.last(chatId, 6);
        StringBuilder sb = new StringBuilder();
        for (Chats.Msg m : msgs) {
            if (m.text == null || m.text.trim().isEmpty()) continue;
            sb.append("you".equals(m.who) ? "owner: " : "you: ").append(m.text.trim()).append('\n');
        }
        return sb.toString().trim();
    }

    /**
     * A question that needs the web. The app searches on its own, with no key and no model that can be
     * retired under him: news and web feeds first, Wikipedia last. The answer is written from those
     * results and carries the source. When the search finds nothing, the answer says so plainly; it
     * never shows a model or endpoint error.
     */
    private void answerQuestion(String chatId, String question, String query) {
        if (!Prefs.hasKey()) {
            Chats.add(chatId, "agent", "There is no model key saved, so I cannot search or answer. Add it in Settings.");
            runOnUiThread(() -> {
                Journal.setState(Journal.State.IDLE, "ready");
                render();
            });
            return;
        }
        String q = query == null || query.isEmpty() ? question : query;
        lastQuestion = question == null ? "" : question;
        lastQuery = q;
        try {
            answerWithSearch(chatId, question, q);
        } catch (Throwable t) {
            // Whatever went wrong, the owner gets a sentence. Silence is the one answer that is never
            // acceptable to a plain question, and this is where that used to happen: the answer step
            // threw, the thread died, and the chat showed nothing at all.
            Journal.line("the answer step failed: " + Crash.firstLine(t));
            final String said = "I could not put an answer together just now. Ask me again, or say it another way.";
            Chats.add(chatId, "agent", said);
            runOnUiThread(() -> {
                Journal.setState(Journal.State.IDLE, "ready");
                render();
            });
        }
    }

    /** The search and the answer, with the fallbacks. Called inside a try, because it can throw. */
    private void answerWithSearch(String chatId, String question, String q) {
        final String history = historyFor(chatId);
        Model.deadline = System.currentTimeMillis() + Deadline.ANSWER_MS;
        final Progress progress = new Progress(System.currentTimeMillis());
        stopAnswer = false;
        runOnUiThread(() -> {
            Journal.setState(Journal.State.IDLE, "searching");
            showLiveAnswer("Thinking");
            render();
        });
        // The grounded call first: the model searches and reads for itself, so an old headline cannot
        // pass for today's news. It is only available on Google's own endpoint with a Free project.
        // Streamed: the words are drawn as they arrive, in a bubble of their own that the final message
        // replaces, so nothing half-written is ever stored as the answer.
        final Model.Ground g = Model.grounded(question, history, soFar -> runOnUiThread(() -> {
            progress.step("Writing", "", System.currentTimeMillis());
            showLiveAnswer(soFar);
        }), progress, () -> stopAnswer);
        runOnUiThread(this::clearLiveAnswer);
        if (g != null && g.ok()) {
            String first = "";
            if (g.sources != null && !g.sources.trim().isEmpty()) {
                first = g.sources.trim().split("\n")[0];
            }
            final String src = first;
            runOnUiThread(() -> {
                showAnswer(chatId, g.text, src);
                Journal.setState(Journal.State.IDLE, "ready");
                render();
            });
            return;
        }
        boolean unavailable = g != null;
        progress.step("Searching the web", q, System.currentTimeMillis());
        runOnUiThread(() -> showLiveAnswer("Searching the web: " + q));
        if (stopAnswer) {
            runOnUiThread(() -> { clearLiveAnswer(); Journal.setState(Journal.State.IDLE, "stopped"); render(); });
            return;
        }
        List<Web.Hit> hits = new ArrayList<>();
        if (hits.isEmpty()) {
            hits = Web.search(q, System.currentTimeMillis() + 15000);
            Journal.line("web search: " + hits.size() + " result(s)");
        }
        progress.step("Checking dates", hits.size() + " result(s)", System.currentTimeMillis());
        runOnUiThread(() -> showLiveAnswer("Checking dates"));
        String answer = Model.answer(question, hits, Device.facts(this), history);
        // Why the write-up came back empty, when it does: the James Webb row took a minute and said nothing.
        Journal.line("answer: " + Model.lastAnswerNote);
        String body = answer == null ? "" : answer.trim();
        String source = "";
        if (!body.isEmpty()) {
            // The model picks a result by number; the app writes the line, so no wrapper can reach the chat.
            int i = body.toLowerCase(Locale.US).lastIndexOf("source:");
            if (i >= 0) {
                source = Web.sourceLine(hits, body.substring(i + 7).trim());
                body = body.substring(0, i).trim();
            } else if (!hits.isEmpty()) {
                source = Web.sourceLine(hits, "1");
            }
        }
        if (body.isEmpty()) {
            // Never a model or endpoint error in the chat: either the results themselves, or a plain word.
            if (hits.isEmpty()) {
                body = "The search came back empty, and I will not guess from memory. Try me again in a moment.";
            } else {
                StringBuilder sb = new StringBuilder("I found these but could not put them into an answer just now:");
                int n = 0;
                for (Web.Hit h : hits) {
                    if (n++ >= 3) break;
                    sb.append("\n- ").append(h.line());
                }
                body = sb.toString();
            }
            source = "";
        }
        if (unavailable) {
            // Say it in the answer, not only in the log: the owner should know the live search did not run.
            body = body + "\n\n" + (g.dead ? "live Google search unavailable" : "live search unavailable");
        }
        final String bodyF = body;
        final String srcF = source;
        Model.deadline = 0;
        final String entry = g != null && g.entry != null ? g.entry : "";
        String worked = progress.summary(System.currentTimeMillis());
        if (Model.lastSettle != null && !Model.lastSettle.isEmpty()) {
            worked = worked + "  \u00b7  " + Model.lastSettle;
        }
        final String workedF = worked;
        runOnUiThread(() -> {
            showAnswer(chatId, bodyF, srcF, entry, workedF);
            // The answer text is stored; the source line and Google's suggestions are drawn here and
            // are never written down.
            Journal.setState(Journal.State.IDLE, "ready");
            render();
        });
    }

    /** The answer goes in the chat, with the source under it when there is one. */
    private void showAnswer(String chatId, String answer, String fallbackSource) {
        showAnswer(chatId, answer, fallbackSource, "", "");
    }

    /** The same, with Google's suggestions drawn live and never stored, and the line the steps collapse into. */
    private void showAnswer(String chatId, String answer, String fallbackSource, String suggestionBlock, String worked) {
        String body = answer == null ? "" : answer.trim();
        String source = "";
        boolean saidNone = false;
        int i = body.toLowerCase(Locale.US).lastIndexOf("source:");
        if (i >= 0) {
            source = body.substring(i + 7).trim();
            body = body.substring(0, i).trim();
            saidNone = source.equalsIgnoreCase("none");
        }
        if (source.isEmpty() && !saidNone) source = fallbackSource;
        if (saidNone) source = "";
        if (body.isEmpty()) body = "I could not find an answer to that.";
        // Stored: the answer text and the collapsed timing line, which is the app's own words. The
        // source line and Google's suggestions are display only, so a reopened chat shows the text and
        // its date and no links at all.
        String stored = worked == null || worked.isEmpty() ? body : body + "\n\n" + worked;
        Chats.add(chatId, "agent", stored);
        // The answer is stored now, so the live bubble has to go: renderChat() returns early while it exists, and
        // the stored answer only appeared once Stop cleared it. That is the "stuck on Checking dates until Stop"
        // the tester saw twice, and it is the bubble, not the model, that was late.
        clearLiveAnswer();
        chatLines = "";
        renderChat();
        if (!source.isEmpty()) {
            TextView src = new TextView(this);
            src.setText("Source: " + source);
            src.setTextSize(12f);
            src.setTextColor(getColor(R.color.dim));
            src.setPadding(dp(6), dp(2), dp(6), dp(6));
            chatList.addView(src);
        }
        if (suggestionBlock != null && !suggestionBlock.isEmpty()) {
            chatList.addView(suggestions(suggestionBlock));
        }
        if (chatScroll != null) chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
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
            return;
        }
        if (code == REQ_MIC) {
            // This used to be dropped on the floor: the owner tapped Live, the phone asked for the
            // microphone, and whatever he answered went nowhere. Voice never started and nothing said
            // why. The answer now carries on with what he asked for.
            boolean ok = granted != null && granted.length > 0 && granted[0] == PackageManager.PERMISSION_GRANTED;
            int what = micFor;
            micFor = 0;
            Journal.line("microphone: " + (ok ? "allowed" : "not allowed"));
            if (!ok) {
                Toast.makeText(this, what == 1
                        ? "Voice needs the microphone. Allow it in Settings, Apps, Freeslide, Permissions."
                        : "Speaking needs the microphone. Allow it in Settings, Apps, Freeslide, Permissions.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (what == 1) toggleLive();
            else if (what == 2) talk();
        }
    }

    /** Android hands the service over a moment after the toggle, so wait instead of sending him back. */
    private void startWhenReady(int tries) {
        if (Setup.connected()) {
            pendingStart = false;
            Journal.clear();
            SessionService.start(this, pendingGoal, "", pendingChat);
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

    /**
     * Live voice: a real time session with the model, which hears him, sees the screen and can act.
     * The text chat is untouched; this is a mode he turns on and off.
     */
    private void toggleLive() {
        if (Live.active) {
            Live.stop();
            live.setContentDescription("Live voice");
            return;
        }
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Journal.line("voice: asking for the microphone before starting");
            micFor = 1;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        if (Runner.running) {
            // A refusal the owner sees as a toast and nobody can find afterwards. It goes in the log
            // too, so a run can tell "refused" apart from "the button was never pressed".
            Journal.line("voice: not started, a task is still running");
            Toast.makeText(this, "A task is running. Stop it first, then turn voice on.", Toast.LENGTH_LONG).show();
            return;
        }
        if (Screen.I == null) {
            Journal.line("voice: not started, screen control is off");
            Toast.makeText(this, "Screen control is off, so voice could not act. Turn it on in Settings.",
                    Toast.LENGTH_LONG).show();
        }
        live.setContentDescription("Connecting to live voice");
        new Thread(() -> {
            final boolean ok = Live.start(this);
            runOnUiThread(() -> {
                live.setContentDescription(ok ? "Live voice on" : "Live voice");
                Toast.makeText(this, ok
                        ? "Voice is on. Talk to me, and say stop when you are done."
                        : "The voice session did not start. The Logs tab says why.",
                        Toast.LENGTH_LONG).show();
                render();
            });
        }, "live-start").start();
    }

    /** Speak inside the app: record here, let the model write what was said, put it in the box. */
    private void talk() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Journal.line("speak: asking for the microphone first");
            micFor = 2;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        if (Voice.recording()) {
            final byte[] wav = Voice.stop();
            mic.setContentDescription("Speak");
            if (wav == null) {
                Toast.makeText(this, "That was too short. Try again and speak for a second.", Toast.LENGTH_SHORT).show();
                return;
            }
            mic.setEnabled(false);
            mic.setContentDescription("Transcribing what you said");
            new Thread(() -> {
                final String said = Model.transcribe(wav);
                runOnUiThread(() -> {
                    mic.setEnabled(true);
                    mic.setContentDescription("Speak");
                    mic.setImageResource(R.drawable.ic_mic);
                    goal.setHint("Say what you want done on this phone");
                    if (said == null || said.trim().isEmpty()) {
                        Toast.makeText(this, "I could not hear that. Try again, or type it.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    goal.setText(said);
                    goal.setSelection(goal.getText().length());
                    // Never mid-run: a run works on another app, and the chat field taking focus raises this
                    // screen and the keyboard over the app the run is working in.
                    if (!Runner.running) goal.requestFocus();
                });
            }, "voice").start();
            return;
        }
        if (!Voice.start()) {
            Toast.makeText(this, "The microphone did not open. Check the permission in Settings.", Toast.LENGTH_LONG).show();
            return;
        }
        mic.setContentDescription("Stop recording");
        // The recording state is visible, not only in the accessibility label: the icon becomes a stop.
        mic.setImageResource(R.drawable.ic_stop);
        goal.setHint("Recording… tap the red square to stop");
        Toast.makeText(this, "Recording. Tap Stop when you are done.", Toast.LENGTH_SHORT).show();
    }

    /**
     * Puts the newest message in view. A reply that lands above the fold reads as no reply at all, which
     * is exactly how it looked on the phone: the answer was there and the thread looked empty.
     */
    private void scrollToNewest() {
        try {
            chatScroll.post(() -> {
                try {
                    chatScroll.fullScroll(android.view.View.FOCUS_DOWN);
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Which control the pill offers, from what is typed. Stop is never hidden by this. */
    private void updateInputs() {
        boolean typed = goal.getText() != null && goal.getText().toString().trim().length() > 0;
        send.setVisibility(typed ? View.VISIBLE : View.GONE);
        mic.setVisibility(typed ? View.GONE : View.VISIBLE);
        live.setVisibility(typed ? View.GONE : View.VISIBLE);
    }

    /**
     * The card: what was asked, the real state and app, and the steps the engine really took, each with
     * the mark its own words give it. Pause, Resume and Stop are the engine's own calls; Redirect is the
     * input box, so it is not a button here.
     */
    /** One tap on the card answers the tier question, and the journal says who answered it. */
    private void sayTier(Prices.Tier tier) {
        Prefs.setBillingTier(tier);
        Journal.line("billing: the owner said the key is on a " + (tier == Prices.Tier.FREE ? "Free" : "Paid")
                + " project, from the home card");
        render();
    }

    /**
     * A run that died with the process leaves its note on the disk and nothing on the screen: the chat
     * showed the request and no reply, and the chip was back to idle. This says what happened, in the
     * chat and on the card, and leaves the one choice there is.
     */
    private void recover() {
        if (recovered) return;
        recovered = true;
        // A card that says running with no run behind it is a run that did not survive the app. Left alone it
        // came back live with a STOP that had nothing to stop, which is the worst state to hand the owner.
        if (!Runner.running && (Journal.state == Journal.State.RUNNING || Journal.state == Journal.State.WAITING)) {
            Journal.line("recovery: the card said running but no run was behind it, so it is not a live run");
            Journal.setState(Journal.State.IDLE, "ready");
        }
        try {
            recoverFromNote();
        } catch (Throwable t) {
            // A note that cannot be read must never stop the app from opening: on 1.44.43 the app died on every
            // relaunch after a mid-run kill, before the card could be drawn. The note is set aside, the journal
            // carries the trace, and the app comes up idle.
            Journal.line("recovery: it failed with " + Crash.firstLine(t) + ", so the note is set aside and the app opens");
            Journal.line(Crash.stack(t));
            try {
                CheckpointStore.clear();
            } catch (Throwable ignored) {
            }
            interrupted = null;
            Journal.setState(Journal.State.IDLE, "ready");
            render();
        }
    }

    private void recoverFromNote() {
        Checkpoint.Saved saved = CheckpointStore.read();
        // Every way of finding nothing is said out loud in the journal. A recovery that silently does
        // nothing is indistinguishable from a recovery that was never wired, and that is what the device
        // round had to guess at.
        if (saved == null) {
            Journal.line("recovery: there is no note on the disk, so nothing was interrupted");
            return;
        }
        if (Runner.running) {
            Journal.line("recovery: a run is going now, so the note is left alone");
            return;
        }
        if (saved.goal.trim().isEmpty()) {
            Journal.line("recovery: the note on the disk has no goal in it, so it is not shown");
            return;
        }
        if (saved.stale(System.currentTimeMillis())) {
            Journal.line("recovery: the note is from an earlier day, so it is not picked up");
            return;
        }
        Journal.line("recovery: a note is on disk from step " + saved.step + ", goal "
                + saved.goal.length() + " characters, "
                + ((System.currentTimeMillis() - saved.savedAtMs) / 1000) + "s old");
        interrupted = saved;
        String chat = saved.chatId == null || saved.chatId.isEmpty() ? Chats.openId() : saved.chatId;
        String line = Interrupted.line(saved);
        boolean said = false;
        for (Chats.Msg m : Journal.chat(chat, 8)) {
            if (m != null && line.equals(m.text)) {
                said = true;
                break;
            }
        }
        if (!said) Journal.said(chat, line);
        Journal.line("recovery: " + line);
        Journal.setState(Journal.State.INTERRUPTED, "interrupted at step " + saved.step);
        render();
    }

    /** Carries on from the note on the disk: the runner reads it and looks at the screen before acting. */
    private void resumeInterrupted() {
        Checkpoint.Saved saved = interrupted;
        if (saved == null) {
            Journal.setState(Journal.State.IDLE, "ready");
            render();
            return;
        }
        String chat = saved.chatId == null || saved.chatId.isEmpty() ? Chats.openId() : saved.chatId;
        Journal.line("recovery: the owner chose to carry on from step " + saved.step);
        interrupted = null;
        SessionService.start(this, saved.goal, "", chat);
    }

    private void renderTaskCard() {
        if (taskCard == null) return;
        try {
            drawTaskCard();
        } catch (Throwable t) {
            taskCard.setVisibility(View.GONE);
            Journal.line("task card: it could not be drawn: " + Crash.firstLine(t));
            Journal.line(Crash.stack(t));
        }
    }

    private void drawTaskCard() {
        Journal.State s = Journal.state;
        boolean active = s == Journal.State.RUNNING || s == Journal.State.WAITING
                || s == Journal.State.PAUSED || s == Journal.State.INTERRUPTED;
        Task t = Runner.task;
        boolean show = active || (t != null && t.state() != Task.State.RUNNING && !Journal.chat(1).isEmpty());
        if (!show) {
            taskCard.setVisibility(View.GONE);
            return;
        }
        taskCard.setVisibility(View.VISIBLE);
        taskCard.removeAllViews();

        TextView goalLine = new TextView(this);
        Checkpoint.Saved dead = s == Journal.State.INTERRUPTED ? interrupted : null;
        String goalText = dead != null ? dead.goal
                : (t == null || t.goal().isEmpty() ? "This task" : t.goal());
        goalLine.setText(goalText.length() > 120 ? goalText.substring(0, 120) + "…" : goalText);
        goalLine.setTextSize(15f);
        goalLine.setTextColor(getColor(R.color.text));
        taskCard.addView(goalLine);

        String app = "";
        try {
            Screen sc = Screen.I;
            app = sc == null ? "" : sc.foreground();
        } catch (Throwable ignored) {
        }
        TextView stateLine = new TextView(this);
        stateLine.setText(TaskCard.stateLine(s == null ? "" : s.name(), Apps.label(this, app))
                + (TaskCard.showDone(t) ? " · done: " + TaskCard.plainEvidence(t.evidence()) : ""));
        stateLine.setTextSize(12f);
        stateLine.setTextColor(getColor(R.color.text_dim));
        stateLine.setPadding(0, dp(4), 0, dp(6));
        taskCard.addView(stateLine);

        if (dead != null) {
            TextView stopped = new TextView(this);
            stopped.setText(Interrupted.cardLine(dead, Setup.screenOn(this) && Screen.I != null));
            stopped.setTextSize(12f);
            stopped.setTextColor(getColor(R.color.warn));
            stopped.setPadding(0, dp(2), 0, dp(6));
            taskCard.addView(stopped);
        }

        List<String> steps = new ArrayList<>();
        for (Chats.Msg m : Journal.chat(40)) if ("step".equals(m.who)) steps.add(m.text);
        for (TaskCard.Row row : TaskCard.rows(steps)) {
            TextView line = new TextView(this);
            String text = row.text.length() > 100 ? row.text.substring(0, 100) + "…" : row.text;
            line.setText(TaskCard.mark(row.verdict) + " · " + text);
            line.setTextSize(12f);
            int colour;
            switch (row.verdict) {
                case DONE:
                    colour = R.color.good;
                    break;
                case BLOCKED:
                    colour = R.color.warn;
                    break;
                case FAILED:
                    colour = R.color.danger;
                    break;
                default:
                    colour = R.color.text_dim;
            }
            line.setTextColor(getColor(colour));
            line.setContentDescription(TaskCard.mark(row.verdict) + ": " + text);
            taskCard.addView(line);
        }

        // The card is rebuilt on every journal line, and during a run that is every step: the buttons used to
        // be new objects each time, so a tap landed DOWN on a button that was gone before UP and STOP did
        // nothing at all. The row and its two buttons are made once and only relabelled.
        //
        // Made once has one trap, and it crashed the app on every resume: a kept view still has its old parent,
        // so adding it again throws "The specified child already has a parent". The row is taken out of whatever
        // holds it before it is added here, and it is the row that is kept, never a button on its own.
        if (cardRow == null) {
            cardRow = new LinearLayout(this);
            cardRow.setOrientation(LinearLayout.HORIZONTAL);
            cardRow.setPadding(0, dp(8), 0, 0);
            cardPause = new Button(this);
            cardStop = new Button(this);
            cardRow.addView(cardPause);
            cardRow.addView(cardStop);
        }
        if (cardRow.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) cardRow.getParent()).removeView(cardRow);
        }
        LinearLayout row = cardRow;
        Button pauseBtn = cardPause;
        boolean canResume = s == Journal.State.PAUSED || s == Journal.State.INTERRUPTED;
        pauseBtn.setText(canResume ? "Resume" : "Pause");
        pauseBtn.setContentDescription(canResume ? "Resume the task" : "Pause the task");
        pauseBtn.setOnClickListener(v -> {
            if (Journal.state == Journal.State.INTERRUPTED) resumeInterrupted();
            else if (Journal.state == Journal.State.PAUSED) Runner.requestResume();
            else Runner.requestPause();
        });
        Button stopBtn = cardStop;
        stopBtn.setText("Stop");
        stopBtn.setContentDescription("Stop the task");
        stopBtn.setOnClickListener(v -> {
            if (Journal.state == Journal.State.INTERRUPTED) {
                // Leaving it there is a decision, so the note goes and the chat says so. Nothing else runs.
                Checkpoint.Saved note = interrupted;
                CheckpointStore.clear();
                interrupted = null;
                // The run's own chat, not whichever chat is open: the line about the owner's stop belongs with
                // the run it stopped, and a person reading it must not see the guard's words instead.
                String chat = note == null || note.chatId == null || note.chatId.isEmpty()
                        ? Chats.openId() : note.chatId;
                Journal.said(chat, "You stopped it, so nothing else ran. It is left where it was.");
                Journal.line("recovery: the owner left the interrupted run where it stopped");
                Journal.setState(Journal.State.STOPPED, "left where it stopped");
                render();
                return;
            }
            // STOP ends the run from any state, including a card that came back after the app was killed and
            // looked live with nothing running behind it. The stop is taken here as well as in the service, so
            // it cannot depend on a worker that may not exist.
            Runner.stop();
            CheckpointStore.clear();
            interrupted = null;
            Journal.setState(Journal.State.STOPPED, "stopped by the owner");
            Journal.line("stop: pressed on the task card, so the run is over");
            SessionService.stop(this);
            render();
        });
        // Only a run that is still going offers PAUSE and STOP. A finished card kept its buttons for the rest of
        // the session, so the owner could press PAUSE on a task that had already ended.
        if (active) {
            taskCard.addView(row);
        } else if (cardRow.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) cardRow.getParent()).removeView(cardRow);
        }
    }

    private void render() {
        // The chip describes the run, and a run belongs to one chat. A brand-new chat was showing "done" and "stopped"
        // from the chat before it, which is the same fault as a card disagreeing with the state, one level up: the
        // surface was not scoped to the thing it describes.
        Journal.State s = Journal.state;
        String runChat = Actions.chatId;
        String openNow = Chats.openId();
        boolean mine = runChat == null || runChat.isEmpty() || openNow == null || openNow.isEmpty()
                || runChat.equals(openNow);
        chip.setText(label(mine ? s : Journal.State.IDLE));
        Chats.Chat open = Chats.open();
        chatTitle.setText(open == null ? "Freeslide" : open.shownTitle());
        renderChat();
        scrollToNewest();
        if (drawerOpen) {
            // A run writes a journal line every step, and each one came through here and rebuilt the chat
            // list: a tap on Logs landed DOWN on a row that was removed before UP, so the drawer could not
            // be tapped at all during a run and the log could not be read. The list is rebuilt only when
            // what it shows has changed.
            String sig = drawerSignature();
            if (!sig.equals(drawerSignature)) {
                drawerSignature = sig;
                renderChats();
            }
        }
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
            case INTERRUPTED:
                color = getColor(R.color.warn);
                break;
            default:
                color = getColor(R.color.dim);
        }
        chip.setTextColor(color);
        boolean busy = s == Journal.State.RUNNING || s == Journal.State.WAITING;
        stop.setEnabled(busy || s == Journal.State.PAUSED);
        stop.setVisibility(busy || s == Journal.State.PAUSED ? View.VISIBLE : View.GONE);
        updateInputs();

        // The question a run is waiting on, in the app. The notification opens this, so a tap in the
        // shade lands on the same words with the same two answers.
        // The question is drawn as a row inside the chat list instead. The card that used to live at the top of the
        // root spilled above the app's own toolbar, and its buttons sat under the floating strip, so the only Allow
        // once on the chat screen belonged to the overlay and a tap on it went to the overlay.
        if (askCard != null) askCard.setVisibility(View.GONE);

        // The task card holds the plan, the steps and the Resume and Stop buttons. Nothing called it, so
        // the interrupted bubble promised two buttons that were never drawn anywhere on the screen.
        renderTaskCard();

        int sc = Setup.state(this);
        boolean on = sc != Setup.OFF;
        boolean live = sc == Setup.LIVE;
        boolean key = Prefs.hasKey();
        boolean askTier = HomeCard.askTier(key, Prefs.billingTier());
        boolean need = !on || !live || !key || askTier;
        setupCard.setVisibility(need ? View.VISIBLE : View.GONE);
        if (setupTier != null) setupTier.setVisibility(askTier ? View.VISIBLE : View.GONE);
        if (need) {
            boolean ar = Setup.arabic();
            StringBuilder sb = new StringBuilder();
            if (!key) sb.append(ar ? "\u0645\u0641\u064a\u0634 \u0645\u0641\u062a\u0627\u062d \u0645\u062d\u0641\u0648\u0638. " : "No API key saved. ");
            if (sc != Setup.LIVE) {
                sb.append(Setup.recovery(this));
                // Only when Android itself is the problem: that is where the limits matter.
                if (sc == Setup.REFUSED || sc == Setup.STARTING) sb.append("\n").append(Setup.limits(this));
            }
            sb.append("\n").append(Setup.diagnostic(this));
            String last = Crash.last(this);
            if (!last.isEmpty()) sb.append("\n").append(ar ? "\u0622\u062e\u0631 \u062e\u0637\u0623: " : "Last error: ").append(last);
            setupWarn.setText(sb.toString().trim());
            setupWarn.setTextDirection(ar ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LOCALE);
            setupBtn.setText(sc == Setup.REFUSED ? "App info"
                    : (sc == Setup.OFF ? "Turn on"
                    : (sc == Setup.STARTING ? "Retry"
                    : (Prefs.hasKey() && Prefs.billingTier() == Prices.Tier.UNKNOWN ? "Say Free" : "Setup"))));
        }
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
            case INTERRUPTED:
                return "interrupted";
            default:
                return "idle";
        }
    }



    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** The chat is the product: what he said, what it is doing, what happened. */
    /** A way back to the newest line when the owner has scrolled up. */
    private void ensureJumpButton() {
        if (jumpLatest != null) return;
        jumpLatest = new TextView(this);
        jumpLatest.setText("Jump to latest");
        jumpLatest.setTextSize(13f);
        jumpLatest.setTextColor(getColor(R.color.text));
        jumpLatest.setBackgroundResource(R.drawable.bg_chip);
        int p = dp(10);
        jumpLatest.setPadding(p, p, p, p);
        jumpLatest.setVisibility(View.GONE);
        jumpLatest.setContentDescription("Jump to the newest message");
        jumpLatest.setOnClickListener(v -> chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN)));
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = dp(96);
        jumpLatest.setLayoutParams(lp);
        ((android.view.ViewGroup) findViewById(R.id.root)).addView(jumpLatest);
    }

    /**
     * The pending question as an ordinary row in the chat list, with the app's own two buttons.
     *
     * This is the answer route that survives screen control being off: it is drawn by the app, in the app's window,
     * and it needs no accessibility service at all. It sits inside the scrollable list so nothing can be drawn over
     * it by an overlay.
     */
    private LinearLayout askRowView(String words) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_card);
        int p = dp(12);
        box.setPadding(p, p, p, p);
        TextView t = new TextView(this);
        t.setText(words);
        t.setTextSize(14f);
        t.setTextColor(getColor(R.color.text));
        box.addView(t);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button yes = new Button(this);
        yes.setText("Allow once");
        yes.setContentDescription("Allow this action once");
        yes.setOnClickListener(v -> {
            Journal.line("ask: the owner answered in the app: allow once");
            Overlay.answerAsk(true);
            render();
        });
        Button no = new Button(this);
        no.setText("Deny");
        no.setContentDescription("Deny this action");
        no.setOnClickListener(v -> {
            Journal.line("ask: the owner answered in the app: deny");
            Overlay.answerAsk(false);
            render();
        });
        row.addView(yes);
        row.addView(no);
        box.addView(row);
        return box;
    }

    private void renderChat() {
        // While an answer streams, the live bubble is the newest line; rebuilding the list under it
        // would throw the half-written answer away on every state change.
        if (liveAnswer != null) return;
        List<Chats.Msg> msgs = Journal.chat(120);
        StringBuilder sig = new StringBuilder();
        for (Chats.Msg m : msgs) sig.append(m.at).append(m.who).append(m.text.length()).append('|');
        if (sig.toString().equals(chatLines)) return;
        String askNow = Overlay.pendingAsk();
        sig.append("|ask:").append(askNow == null ? "" : askNow);
        chatLines = sig.toString();
        chatList.removeAllViews();
        if (askNow != null) chatList.addView(askRowView(askNow));
        if (msgs.isEmpty()) {
            chatList.addView(emptyState());
            return;
        }
        for (Chats.Msg m : msgs) {
            chatList.addView(bubble(m));
            if (!"you".equals(m.who) && m.at > 0) {
                TextView when = new TextView(this);
                when.setText(new java.text.SimpleDateFormat("d MMM, HH:mm", Locale.US).format(new java.util.Date(m.at)));
                when.setTextColor(getColor(R.color.dim));
                when.setTextSize(10f);
                int wp = dp(4);
                when.setPadding(wp, 0, wp, 0);
                chatList.addView(when);
            }
        }
        // The dots say one thing only: the owner has spoken, the run is still going, and no text has
        // come back yet. Nothing else is ever shown in their place.
        Chats.Msg last = msgs.get(msgs.size() - 1);
        if (ChatFlow.awaitingReply(Journal.state == null ? "" : Journal.state.name(), last.who)) {
            TextView dots = new TextView(this);
            dots.setText("•••");
            dots.setTextSize(17f);
            dots.setTextColor(getColor(R.color.text_dim));
            dots.setContentDescription("Working");
            int p = dp(6);
            dots.setPadding(p, p, p, p);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.START;
            lp.topMargin = dp(7);
            dots.setLayoutParams(lp);
            chatList.addView(dots);
        }
        // Auto-scroll only when the owner is already at the bottom; otherwise leave the view where it is
        // and offer a way back to the newest line.
        boolean atBottom = !chatScroll.canScrollVertically(1);
        if (atBottom) chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        if (jumpLatest != null) jumpLatest.setVisibility(atBottom ? View.GONE : View.VISIBLE);
        // Ask the same question again, without ever re-running a phone action: this path answers, it
        // does not act.
        if (!lastQuestion.isEmpty() && !Runner.running && !"you".equals(last.who)) {
            TextView again = new TextView(this);
            again.setText("Regenerate");
            again.setContentDescription("Ask the same question again");
            again.setTextSize(12f);
            again.setTextColor(getColor(R.color.dim));
            again.setBackgroundResource(R.drawable.bg_chip);
            int rp = dp(10);
            again.setPadding(rp, rp / 2, rp, rp / 2);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.gravity = Gravity.START;
            rlp.topMargin = dp(6);
            again.setOnClickListener(v -> {
                final String qq = lastQuestion, q2 = lastQuery, chat = Chats.openId();
                new Thread(() -> answerQuestion(chat, qq, q2), "regenerate").start();
            });
            chatList.addView(again, rlp);
        }
    }

    /**
     * What an empty chat shows: the orb, one line, and up to three cards. The cards are goals he has
     * really typed before; when there are none, there are no cards, and nothing is invented.
     */
    private View emptyState() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = dp(16);
        box.setPadding(p, dp(32), p, p);

        OrbView orb = new OrbView(this);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(dp(72), dp(72));
        op.gravity = Gravity.CENTER_HORIZONTAL;
        orb.setLayoutParams(op);
        orb.setLook(Orb.look("SETUP"));
        orb.setContentDescription("Freeslide");
        box.addView(orb);

        TextView line = new TextView(this);
        line.setText("What should I do on your phone?");
        line.setTextSize(17f);
        line.setTextColor(getColor(R.color.text));
        line.setGravity(Gravity.CENTER);
        line.setPadding(0, dp(16), 0, dp(16));
        box.addView(line);

        List<String> past = new ArrayList<>();
        for (Chats.Chat c : Chats.all()) {
            for (Chats.Msg m : c.msgs) if ("you".equals(m.who)) past.add(m.text);
        }
        java.util.Collections.reverse(past);
        List<String> cards = Suggestions.from(past, goal.getText() == null ? "" : goal.getText().toString());
        for (final String s : cards) {
            TextView card = new TextView(this);
            card.setText(s);
            card.setTextSize(15f);
            card.setTextColor(getColor(R.color.text));
            card.setBackgroundResource(R.drawable.bg_card);
            int cp = dp(14);
            card.setPadding(cp, cp, cp, cp);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            card.setLayoutParams(lp);
            card.setContentDescription("Suggestion: " + s);
            // It fills the box and never sends: sending is his decision.
            card.setOnClickListener(v -> {
                goal.setText(s);
                goal.setSelection(s.length());
                updateInputs();
            });
            box.addView(card);
        }
        return box;
    }

    /**
     * Google's search suggestions for an answer, drawn exactly as Google sent them.
     *
     * The terms say they must be shown with the grounded result, up to five, and must not be modified,
     * so this is their own HTML in a small WebView with JavaScript off and every link going out to the
     * browser. It is drawn again when the chat is reopened, because the block is stored with the message.
     */
    private View suggestions(String html) {
        android.webkit.WebView w = new android.webkit.WebView(this);
        w.getSettings().setJavaScriptEnabled(false);
        w.getSettings().setAllowFileAccess(false);
        w.getSettings().setAllowContentAccess(false);
        w.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        w.setFocusable(false);
        w.setWebViewClient(new android.webkit.WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(android.webkit.WebView v, String url) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
                } catch (Throwable ignored) {
                }
                return true;
            }
        });
        w.loadDataWithBaseURL("https://www.google.com/", html, "text/html", "UTF-8", null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64));
        lp.gravity = Gravity.START;
        lp.topMargin = dp(2);
        w.setLayoutParams(lp);
        w.setContentDescription("Search suggestions from Google");
        return w;
    }

    private TextView bubble(Chats.Msg m) {
        boolean you = "you".equals(m.who);
        boolean step = "step".equals(m.who);
        TextView t = new TextView(this);
        Markup.Rendered rich = Markup.render(m.text);
        android.text.SpannableStringBuilder drawn = new android.text.SpannableStringBuilder(rich.text);
        boolean links = false;
        for (Markup.Span sp : rich.spans) {
            if (sp.end <= sp.start) continue;
            if (sp.kind == Markup.BOLD) {
                drawn.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        sp.start, sp.end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (sp.kind == Markup.LINK) {
                links = true;
                drawn.setSpan(new android.text.style.URLSpan(sp.url),
                        sp.start, sp.end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                drawn.setSpan(new android.text.style.ForegroundColorSpan(getColor(R.color.accent)),
                        sp.start, sp.end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        t.setText(drawn);
        if (links) t.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        if (Markup.isRtl(rich.text)) {
            // Arabic reads right to left, so the line starts at the right edge of the bubble.
            t.setTextDirection(View.TEXT_DIRECTION_RTL);
            t.setGravity(Gravity.START);
        }
        t.setTextSize(you ? 15f : 14f);
        t.setTextColor(step ? getColor(R.color.dim) : getColor(R.color.text));
        t.setBackgroundResource(you ? R.drawable.bg_bubble_you : R.drawable.bg_bubble);
        int p = dp(11);
        t.setPadding(p, p, p, p);
        t.setLineSpacing(dp(3), 1f);
        t.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.86f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = you ? Gravity.END : Gravity.START;
        lp.topMargin = dp(7);
        t.setLayoutParams(lp);
        // Copy and select, by long press and by an accessibility action, so the same thing is reachable
        // without a long press.
        final String body = m.text == null ? "" : m.text;
        t.setOnLongClickListener(v -> {
            messageMenu(body);
            return true;
        });
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_COPY) {
                    copy(body);
                    return true;
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
        String low = m.text == null ? "" : m.text.toLowerCase(Locale.US);
        if (!you && (low.startsWith("i stopped") || low.startsWith("stopped") || low.startsWith("done"))) {
            t.setOnClickListener(v -> startActivity(new Intent(this, LogsActivity.class)));
        }
        return t;
    }

    /**
     * The sheet behind the title: the models this phone is set up for, with the price rule's own note,
     * and the action speed under them with its three stops.
     */
    private void showModelSheet() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        box.setPadding(p, p, p, p);
        box.setBackgroundColor(getColor(R.color.surface));

        TextView header = new TextView(this);
        header.setText(ModelSheet.header());
        header.setTextSize(13f);
        header.setTextColor(getColor(R.color.text_dim));
        box.addView(header);

        for (final ModelSheet.Row row : ModelSheet.rows(Prefs.chain(), Prefs.model())) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.VERTICAL);
            line.setBackgroundResource(R.drawable.bg_row);
            int lp = dp(12);
            line.setPadding(lp, lp, lp, lp);
            TextView name = new TextView(this);
            name.setText((row.current ? "● " : "○ ") + row.model);
            name.setTextSize(15f);
            name.setTextColor(row.current ? getColor(R.color.accent) : getColor(R.color.text));
            TextView note = new TextView(this);
            note.setText(row.note);
            note.setTextSize(12f);
            note.setTextColor(getColor(R.color.text_dim));
            line.addView(name);
            line.addView(note);
            line.setContentDescription(row.model + ", " + row.note + (row.current ? ", in use" : ""));
            line.setOnClickListener(v -> {
                Prefs.setModel(row.model);
                Journal.line("model: the owner chose " + row.model);
                render();
            });
            LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lpl.topMargin = dp(6);
            line.setLayoutParams(lpl);
            box.addView(line);
        }

        TextView speedTitle = new TextView(this);
        speedTitle.setText("Action speed");
        speedTitle.setTextSize(15f);
        speedTitle.setTextColor(getColor(R.color.text));
        speedTitle.setPadding(0, dp(18), 0, dp(6));
        box.addView(speedTitle);

        final SpeedSnap snap = new SpeedSnap(Prefs.actionSpeed());
        SpeedSlider slider = new SpeedSlider(this, snap, index -> {
            Prefs.setActionSpeed(index);
            Journal.line("speed: the owner chose " + SpeedSnap.NAMES[index]);
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(80), dp(200));
        slp.gravity = Gravity.CENTER_HORIZONTAL;
        slider.setLayoutParams(slp);
        box.addView(slider);

        // The alternative for anyone who cannot drag: three real choices.
        for (int i = 0; i < SpeedSnap.STOPS.length; i++) {
            final int index = i;
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setText(SpeedSnap.NAMES[i] + " · " + SpeedSnap.STOPS[i] + " ms");
            rb.setChecked(i == snap.committedIndex());
            rb.setTextColor(getColor(R.color.text));
            rb.setOnClickListener(v -> {
                int chosen = snap.choose(index);
                Prefs.setActionSpeed(chosen);
                Journal.line("speed: the owner chose " + SpeedSnap.NAMES[chosen]);
            });
            box.addView(rb);
        }
        TextView caption = new TextView(this);
        caption.setText(SpeedSnap.caption());
        caption.setTextSize(12f);
        caption.setTextColor(getColor(R.color.text_dim));
        box.addView(caption);

        // A real bottom sheet: it rises from the bottom edge, takes the focus, and stays above the
        // keyboard because the window resizes with it.
        final android.app.Dialog sheet = new android.app.Dialog(this);
        android.widget.ScrollView scroller = new android.widget.ScrollView(this);
        scroller.addView(box);
        sheet.setContentView(scroller);
        android.view.Window w = sheet.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setWindowAnimations(android.R.style.Animation_Dialog);
        }
        // A sheet with no way out is worse than the row it costs: on a device the owner was left on this sheet with
        // no tap and no back key that closed it. It closes on a tap outside, on the back key, and on a control of its
        // own, and none of the three depends on the other two working.
        sheet.setCancelable(true);
        sheet.setCanceledOnTouchOutside(true);
        TextView close = new TextView(this);
        close.setText("Close");
        close.setTextSize(15f);
        close.setTextColor(getColor(R.color.accent));
        close.setGravity(Gravity.END);
        close.setPadding(0, 0, 0, dp(8));
        close.setContentDescription("Close this sheet");
        close.setOnClickListener(v -> sheet.dismiss());
        box.addView(close, 0);
        sheet.setOnKeyListener((d, code, e) -> {
            if (code == android.view.KeyEvent.KEYCODE_BACK) {
                d.dismiss();
                return true;
            }
            return false;
        });
        modelSheet = sheet;
        sheet.setOnDismissListener(d -> modelSheet = null);
        sheet.show();
        if (w != null) {
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.7f));
            if (!Motion.reduced(animatorScaleOf(this))) {
                box.setTranslationY(dp(48));
                box.animate().translationY(0f).setDuration(Motion.SHEET).start();
            }
        }
    }

    /** The phone's animator scale, for the screens that animate themselves. */
    static float animatorScaleOf(android.content.Context c) {
        try {
            return android.provider.Settings.Global.getFloat(c.getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Throwable t) {
            return 1f;
        }
    }

    /** What a message offers: copy it, or open it where its text can be selected. */
    private void messageMenu(final String body) {
        new AlertDialog.Builder(this)
                .setItems(new String[]{"Copy", "Select text"}, (d, which) -> {
                    if (which == 0) copy(body);
                    else selectText(body);
                })
                .show();
    }

    private void copy(String body) {
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Freeslide", body));
            android.widget.Toast.makeText(this, "Copied", android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Journal.line("copy: the clipboard refused it (" + Crash.firstLine(t) + ")");
        }
    }

    private void selectText(String body) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setText(body);
        e.setSelection(0, body.length());
        e.setTextIsSelectable(true);
        e.setTextColor(getColor(R.color.text));
        e.setBackgroundColor(getColor(R.color.surface));
        int p = dp(12);
        e.setPadding(p, p, p, p);
        new AlertDialog.Builder(this)
                .setTitle("Select text")
                .setView(e)
                .setPositiveButton("Done", null)
                .show();
    }

    /** The chats, newest first, in the drawer. Tap to open, long-press to rename or delete. */
    /** What the drawer shows, in one string, so it is rebuilt only when that changes. */
    private String drawerSignature() {
        StringBuilder sb = new StringBuilder();
        List<Chats.Chat> chats = Chats.all();
        for (Chats.Chat c : chats) {
            sb.append(c.id).append('|').append(c.shownTitle()).append('\n');
        }
        return sb.toString();
    }

    private void renderChats() {
        drawerChats.removeAllViews();
        final List<Chats.Chat> chats = Chats.all();
        // A fresh install has no chats. An empty area under "Chats" reads as a list that failed to
        // load, so it says what it is instead: one line, and no row that was never created.
        if (!DrawerList.hasRows(chats.size())) {
            TextView none = new TextView(this);
            none.setText(DrawerList.emptyLine(chats.size()));
            none.setTextColor(getColor(R.color.dim));
            none.setTextSize(13f);
            none.setLineSpacing(dp(2), 1f);
            int np = dp(12);
            none.setPadding(np, np, np, np);
            drawerChats.addView(none);
            return;
        }
        for (final Chats.Chat c : chats) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.bg_bubble);
            int p = dp(12);
            row.setPadding(p, p, p, p);

            TextView title = new TextView(this);
            title.setText(c.shownTitle());
            title.setTextColor(getColor(R.color.text));
            title.setTextSize(15f);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);

            TextView sub = new TextView(this);
            String last = c.msgs.isEmpty() ? "" : c.msgs.get(c.msgs.size() - 1).text;
            String count = c.msgs.size() + (c.msgs.size() == 1 ? " message" : " messages");
            sub.setText(last.isEmpty() ? count : count + " · " + last.replace('\n', ' '));
            sub.setTextColor(getColor(R.color.dim));
            sub.setTextSize(12f);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);

            row.addView(title);
            row.addView(sub);
            if (c.id.equals(Chats.openId())) title.setTextColor(getColor(R.color.accent));

            row.setOnClickListener(v -> {
                Chats.open(c.id);
                openDrawer(false);
                render();
            });
            row.setOnLongClickListener(v -> {
                chatMenu(c);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            drawerChats.addView(row, lp);
        }
    }

    private void chatMenu(final Chats.Chat c) {
        new AlertDialog.Builder(this)
                .setTitle(c.shownTitle())
                .setItems(new String[]{"Rename", "Delete"}, (d, which) -> {
                    if (which == 0) renameChat(c);
                    else deleteChat(c);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void renameChat(final Chats.Chat c) {
        final EditText box = new EditText(this);
        box.setText(c.title == null ? "" : c.title);
        box.setHint("Chat name");
        box.setSingleLine(true);
        box.setTextColor(getColor(R.color.text));
        new AlertDialog.Builder(this)
                .setTitle("Rename chat")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    Chats.rename(c.id, box.getText().toString());
                    renderChats();
                    Chats.Chat open = Chats.open();
                    if (open != null && open.id.equals(c.id)) chatTitle.setText(open.shownTitle());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteChat(final Chats.Chat c) {
        new AlertDialog.Builder(this)
                .setTitle("Delete this chat?")
                .setMessage(c.shownTitle() + "\n\nIts messages are removed from this phone. This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    Chats.remove(c.id);
                    openDrawer(true);
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

}
