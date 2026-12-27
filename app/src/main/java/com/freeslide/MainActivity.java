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

    private static final int REQ_SPEECH = 7;
    private static final int REQ_NOTIFY = 8;

    private EditText goal;
    private Button send, stop, mic, setupBtn, setupRow;
    private TextView status, plan, log, chip, setupWarn, modelChip;
    private LinearLayout runs, setupCard, chatList, chatsList;
    private android.widget.ScrollView chatScroll, chatsScroll;
    private TextView chatTitle;
    private String chatLines = "";
    private boolean showingChats = false;

    private final Runnable refresh = this::render;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean pendingStart = false;
    private boolean notifyAsked = false;
    private boolean awaitingBattery = false;
    private String pendingGoal = "";
    private String pendingChat = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        Chats.init(this);
        Crash.install(this);
        setContentView(R.layout.activity_main);
        applyInsets(findViewById(R.id.root));

        goal = findViewById(R.id.goal);
        send = findViewById(R.id.send);
        chatList = findViewById(R.id.chatList);
        chatScroll = findViewById(R.id.chatScroll);
        chatsList = findViewById(R.id.chatsList);
        chatsScroll = findViewById(R.id.chatsScroll);
        chatTitle = findViewById(R.id.chatTitle);
        chatTitle.setOnClickListener(v -> showChats(!showingChats));
        findViewById(R.id.newChat).setOnClickListener(v -> {
            Chats.newChat();
            showChats(false);
            render();
        });
        stop = findViewById(R.id.stop);
        mic = findViewById(R.id.mic);
        setupBtn = findViewById(R.id.setupBtn);
        setupRow = findViewById(R.id.setupRow);
        status = findViewById(R.id.status);
        plan = findViewById(R.id.plan);
        log = findViewById(R.id.log);
        chip = findViewById(R.id.chip);
        modelChip = findViewById(R.id.modelChip);
        setupWarn = findViewById(R.id.setupWarn);
        runs = findViewById(R.id.runs);
        setupCard = findViewById(R.id.setupCard);

        findViewById(R.id.tabChat).setOnClickListener(v -> showTab(true));
        findViewById(R.id.tabLogs).setOnClickListener(v -> showTab(false));
        findViewById(R.id.tabSettings).setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));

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

    /** Chat is home. Logs is the same journal he had, one tab over. */
    private void showTab(boolean chatTab) {
        findViewById(R.id.chatSection).setVisibility(chatTab ? View.VISIBLE : View.GONE);
        findViewById(R.id.logsSection).setVisibility(chatTab ? View.GONE : View.VISIBLE);
    }

    private void begin(String chatId, String g) {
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
            Journal.setState(Journal.State.IDLE, "Screen control is off. Turn it on once, then send again.");
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(goal.getWindowToken(), 0);
        pendingGoal = g;
        permissionsThenStart();
    }

    /**
     * Keeps the input above the navigation bar and above the keyboard. Android 15 and 16 draw the app
     * behind both, so the padding has to come from the insets, not from the window.
     */
    static void applyInsets(final View root) {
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

    /** Asks the model whether this is a task or just talk, so a greeting never becomes a run. */
    private void think(final String chatId, final String t) {
        Journal.setState(Journal.State.IDLE, "reading that");
        render();
        new Thread(() -> {
            final Model.Ask a = Model.triage(t);
            runOnUiThread(() -> {
                if (a.task) {
                    begin(chatId, a.goal.isEmpty() ? t : a.goal);
                } else {
                    Chats.add(chatId, "agent", a.reply.isEmpty() ? "Yes?" : a.reply);
                    Journal.setState(Journal.State.IDLE, "ready");
                    render();
                }
            });
        }, "triage").start();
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
        Chats.Chat open = Chats.open();
        chatTitle.setText(showingChats ? "Chats" : (open == null ? "Freeslide" : open.shownTitle()));
        if (showingChats) renderChats();
        else renderChat();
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
        stop.setEnabled(busy || s == Journal.State.PAUSED);
        stop.setVisibility(busy || s == Journal.State.PAUSED ? View.VISIBLE : View.GONE);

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

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** The chat is the product: what he said, what it is doing, what happened. */
    private void renderChat() {
        if (showingChats) return;
        List<Chats.Msg> msgs = Journal.chat(120);
        StringBuilder sig = new StringBuilder();
        for (Chats.Msg m : msgs) sig.append(m.at).append(m.who).append(m.text.length()).append('|');
        if (sig.toString().equals(chatLines)) return;
        chatLines = sig.toString();
        chatList.removeAllViews();
        if (msgs.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("Say what you want it to do. It answers here, does it, and says what happened.");
            t.setTextColor(getColor(R.color.dim));
            t.setTextSize(14f);
            int p = dp(6);
            t.setPadding(p, p, p, p);
            chatList.addView(t);
            return;
        }
        for (Chats.Msg m : msgs) chatList.addView(bubble(m));
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private TextView bubble(Chats.Msg m) {
        boolean you = "you".equals(m.who);
        boolean step = "step".equals(m.who);
        TextView t = new TextView(this);
        t.setText(m.text);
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
        return t;
    }

    /** The chats, newest first. Tapping one opens it; long-pressing offers rename and delete. */
    private void renderChats() {
        chatsList.removeAllViews();
        TextView hint = new TextView(this);
        hint.setText("Tap a chat to open it. Long-press one to rename or delete it.");
        hint.setTextColor(getColor(R.color.dim));
        hint.setTextSize(12f);
        hint.setPadding(dp(4), dp(2), dp(4), dp(10));
        chatsList.addView(hint);
        for (final Chats.Chat c : Chats.all()) {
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
                showChats(false);
                render();
            });
            row.setOnLongClickListener(v -> {
                chatMenu(c);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            chatsList.addView(row, lp);
        }
    }

    private void showChats(boolean on) {
        showingChats = on;
        chatsScroll.setVisibility(on ? View.VISIBLE : View.GONE);
        chatScroll.setVisibility(on ? View.GONE : View.VISIBLE);
        Chats.Chat open = Chats.open();
        chatTitle.setText(on ? "Chats" : (open == null ? "Freeslide" : open.shownTitle()));
        if (on) {
            renderChats();
        } else {
            chatLines = "";
            renderChat();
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
                    showChats(true);
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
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
