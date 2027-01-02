package com.freeslide;

import android.content.Context;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Turns one line of the model's reply into one thing done on the phone. */
public final class Actions {

    static final StringBuilder OBS = new StringBuilder();
    static boolean pendingShot = false;
    static boolean finished = false;
    static boolean failed = false;
    static String closing = "";

    private static int count = 0;
    static int noChange = 0;
    /** Failures with no change on screen, per kind of action, so each kind gets its own small budget. */
    private static final java.util.Map<String, Integer> kindFails = new java.util.HashMap<>();
    /** The kind of action that has used up its budget, empty when none has. */
    static String deadKind = "";

    static int kindFails(String kind) {
        Integer n = kindFails.get(kind);
        return n == null ? 0 : n;
    }

    /** How many silent failures each kind of action gets before the model is told to stop using it. */
    private static int capFor(String cmd) {
        switch (cmd) {
            case "press":
            case "long":
            case "tap":
            case "open":
                return 1;
            case "type":
            case "enter":
            case "keys":
            case "swipe":
            case "drag":
                return 2;
            case "scroll":
                return 4;
            default:
                return 0;
        }
    }
    private static final int MAX_ACTIONS = 240;

    static int count() {
        return count;
    }

    private static final Set<String> allowed = new HashSet<>();

    /** Which reading of the screen the list the model is working from belongs to. */
    static volatile long promptReading = 0;

    /**
     * The fingerprint of the list the model is working from.
     *
     * This is what a command is checked against, not the reading counter: the counter moves whenever the
     * screen is read, and a re-read that finds the same screen must not make a good command look stale.
     */
    static volatile String promptFingerprint = "";

    /**
     * Which task the owner approved this for. An approval belongs to the task and the screen it was
     * asked on, so it expires when either changes.
     */
    static volatile String taskId = "";

    /** The step of the task, so an action id says which step it belongs to. */
    static volatile int step = 0;

    /** The chat and the goal of this run, so a checkpoint can be written from here. */
    static volatile String chatId = "";
    static volatile String goal = "";

    /**
     * An action that was in flight when a run stopped, so its result is unknown. It is asked about again
     * even if it would normally be free: running a send twice is how a message goes out twice.
     */
    static volatile String unknownPending = "";

    /** What the chat says when the owner said no to the ask: read and cleared when the run ends. */
    static volatile String refused = "";

    /** The action being run, and the last one that ended, for the journal and the checkpoint. */
    static volatile Action last = null;

    /** When the last action ended, and how many screen events had arrived by then. */
    static volatile long lastAtMs = 0;
    static volatile int lastEventCount = 0;
    private static int actionSeq = 0;

    static Action lastAction() {
        return last;
    }
    private static boolean firstApp = true;

    private static final Pattern SENDS = Pattern.compile(
            "(?i)\\b(send|pay|buy|order|book|delete|remove|transfer|purchase|subscribe|call|post|publish|confirm|install)\\b");
    private static final String[] MONEY = {
            "bank", "wallet", "paypal", "instapay", "fawry", "binance", "vodafone", "etisalat", "stc", "paymob"
    };

    /** One call, one session: approvals and the action count never carry over from the last one. */
    static void reset() {
        OBS.setLength(0);
        Journal.clearOutcomes();
        pendingShot = false;
        finished = false;
        failed = false;
        closing = "";
        count = 0;
        noChange = 0;
        kindFails.clear();
        deadKind = "";
        allowed.clear();
        promptFingerprint = "";
        taskId = "";
        last = null;
        actionSeq = 0;
        unknownPending = "";
        firstApp = true;
    }

    private static String unquote(String s) {
        String t = s.trim();
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1);
        return t;
    }

    /** The words after the first n numbers, which is the reason a command gives for itself. */
    private static String afterNumbers(String s, int n) {
        if (s == null) return "";
        String rest = s.trim();
        for (int i = 0; i < n; i++) {
            rest = rest.replaceFirst("^\\s*-?\\d+", "");
        }
        return rest.trim();
    }

    private static int[] nums(String s) {
        String[] parts = s.trim().split("[\\s,]+");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Math.round(Float.parseFloat(parts[i]));
            } catch (Throwable t) {
                out[i] = Integer.MIN_VALUE;
            }
        }
        return out;
    }

    /** The screen's own words as one block, for a check that reads them rather than counts them. */
    private static String text(java.util.List<String> lines) {
        return lines == null ? "" : String.join("\n", lines);
    }

    /** The commands this step could not run at all, so the run can hand them back as a correction. */
    private static final java.util.List<String> stepErrors = new java.util.ArrayList<>();

    static void clearStepErrors() {
        synchronized (stepErrors) {
            stepErrors.clear();
        }
    }

    static java.util.List<String> stepErrors() {
        synchronized (stepErrors) {
            return new java.util.ArrayList<>(stepErrors);
        }
    }

    private static void log(String shown, String result) {
        if (result != null && (result.startsWith("error:") || result.startsWith("denied:"))) {
            synchronized (stepErrors) {
                if (stepErrors.size() < 6) stepErrors.add(shown + " -> " + result);
            }
        }
        String line = shown + " -> " + result;
        Journal.line(line);
        if (SessionService.overlayReady()) Overlay.showLine(SessionService.ctx(), shown);
    }

    private static String gate(String cmd, String arg, int id, Screen svc) {
        String pkg = svc.foreground();
        String label = id > 0 ? svc.label(id) : "";
        if ("enter".equals(cmd)) {
            // Enter sends in a chat field and searches in a search field. The field says which.
            label = svc.focusedLabel();
        }
        if (firstApp) {
            firstApp = false;
            if (!pkg.isEmpty()) allowed.add(pkg);
        }
        // A number or a point only means what it meant on the list it was read from. Checked against the
        // list in hand, so a re-read that found the same screen invalidates nothing, and a screen that
        // really moved invalidates everything built from the old one.
        // The screen in front, in three states rather than two: another app, this app, or one the phone
        // will not name. From the last two only the commands that leave a screen are allowed, so a run
        // that starts on this app's own screen can still get out instead of pressing nothing.
        // Bookkeeping is not an action: saying the plan, noting something, or writing done must never be asked
        // about and must never move the phone. On the owner's phone a "plan" line was treated as an action, which
        // sent the phone home and then raised an approval card for it.
        if (isBookkeeping(cmd)) return null;
        // The dispatcher's own rule, before any other check: nothing is dispatched unless the run may act. A view
        // that says "working" while the state is waiting is the bug this stops at the source.
        // Checked here as well as on every observation: a run waiting on a model call is not observing, so a consent
        // dialog that appears in that gap used to be invisible until the next step, and the card said running.
        String askingNow = "";
        try {
            askingNow = Runner.permissionInFront(java.util.Collections.<String>emptyList(), "");
        } catch (Throwable ignored) {
        }
        if (!askingNow.isEmpty()) {
            Runner.notePermission(askingNow);
            return Permission.refused(askingNow);
        }
        if (!AgentState.mayDispatch(Journal.agent)) {
            return "hard:the run is " + Journal.agent.name().toLowerCase(java.util.Locale.ROOT)
                    + ", so nothing is pressed until that is answered";
        }
        // A permission dialog in front is the owner's decision, and nothing on that screen is the run's to press:
        // answering it for him is the one thing this app must never do.
        String asking = Runner.permissionUp();
        if (asking != null && !asking.isEmpty()) return Permission.refused(asking);
        // A timer with nothing entered does not start: pressing Start on 00:00:00 changes nothing, and twice of it
        // ends the run on the no-progress guard with the goal unfinished. The duration is the task, so the press is
        // refused with the thing to do instead.
        try {
            String screenNow = text(svc.snapshot());
            String noDuration = Timers.emptyStart(goal, cmd, label, screenNow);
            if (!noDuration.isEmpty()) {
                Journal.line("timer: refused " + cmd + " on an empty timer");
                return "hard:" + noDuration;
            }
        } catch (Throwable ignored) {
        }
        // A preset sets exactly what it says. The run at 15:58 fell back to "Start 5 minutes timer" on a 7 minute goal
        // and left a timer nobody asked for running, which is a wrong action, not a harmless one.
        try {
            int named = Timers.named(label);
            int wanted = Timers.asked(goal);
            if (named > 0 && wanted > 0 && named != wanted && ("press".equals(cmd) || "tap".equals(cmd))) {
                Journal.line("timer: refused a control that sets " + named + "s on a goal that asks for " + wanted + "s");
                return "hard:that control sets " + Timers.words(named) + " and the owner asked for " + Timers.words(wanted)
                        + ". Pressing it would start a timer he did not ask for. Set the length he asked for on the keypad"
                        + " instead, or write fail and say the app could not set it";
            }
        } catch (Throwable ignored) {
        }
        // Start is the last place a wrong timer can be stopped. The run at 17:48 read "Timer for 7 seconds" and started
        // it on a 7 minute goal, twice. Whatever the keypad did, the display is the truth, and it is read here before
        // the button that starts it is pressed.
        try {
            String lab2 = label == null ? "" : label.toLowerCase(java.util.Locale.ROOT);
            if (("press".equals(cmd) || "tap".equals(cmd)) && lab2.contains("start") && Timers.asks(goal)) {
                int wanted = Timers.asked(goal);
                String scr = text(svc.snapshot());
                int got = Timers.shown(scr);
                if (wanted > 0 && got > 0 && got != wanted) {
                    Journal.line("timer: refused Start, the display reads " + got + "s and the goal asks for " + wanted + "s");
                    return "hard:the timer on the screen reads " + Timers.words(got) + " and the owner asked for "
                            + Timers.words(wanted) + ", so Start is not pressed. Clear the digits and set "
                            + Timers.words(wanted) + " so the display reads that, or write fail and say the app could not "
                            + "set it";
                }
            }
        } catch (Throwable ignored) {
        }
        // Clock's timer has three columns and a digit lands in whichever one is active. Detecting the active column
        // from the tree kept being one press late (the digit landed in seconds, then the app pressed minutes), so the
        // column is pressed before the digit, every time, when the goal asks for minutes: pressing the column that is
        // already active costs nothing, and pressing the right one first is the whole task.
        try {
            String lab = label == null ? "" : label.trim().toLowerCase(java.util.Locale.ROOT);
            // A keypad key is a digit whether or not the phone calls it one: the owner's phone showed the press as
            // "7" and the guard, which only looked for the word "digit", let it through into the seconds column.
            boolean digitKey = lab.contains("digit") || lab.matches("\\d{1,2}")
                    || lab.matches("\"?\\d{1,2}\"?");
            // Any press on a timer screen of a minutes goal puts the minutes column first: the run at 15:18 refused to
            // press a digit because it had decided the keypad enters seconds, and gave up with the timer at 7 seconds.
            // The column is pressed here whether the control is a digit, a delete key or Start, so no later press can
            // land in the wrong unit.
            if (Timers.asks(goal) && ("press".equals(cmd) || "tap".equals(cmd))
                    && (digitKey || svc.timerColumnId("minute") > 0)) {
                int want = Timers.asked(goal);
                int minuteId = svc.timerColumnId("minute");
                if (want >= 60 && minuteId > 0) {
                    String col = svc.timerColumn();
                    if (!"minutes".equals(col)) {
                        svc.press(minuteId, false);
                        Journal.line("timer: pressed " + minuteId + " itself, the minutes column, before the digit (the "
                                + (col.isEmpty() ? "active" : col) + " column was active and the goal asks for minutes)");
                        // The press has to take. Pressing and hoping is what put the 7 in the seconds column: the
                        // minutes column was pressed, the screen did not move, and the digit went where it was before.
                        // Read it back for the journal only. Clock does not carry the active column in its tree, so an
                        // empty read is the normal answer and pressing again on it made two presses and a line that
                        // reads like a failure. The press itself is what moves the column.
                        try {
                            svc.observe();
                            Journal.line("timer: the minutes column was pressed; the read-back says "
                                    + (svc.timerColumn().isEmpty() ? "nothing, which is normal on Clock" : svc.timerColumn()));
                        } catch (Throwable t) {
                            Journal.line("timer: the column could not be read back: " + Crash.firstLine(t));
                        }
                    }
                } else if (want >= 60 && minuteId <= 0) {
                    Journal.line("timer: a digit was about to be pressed for minutes, and no minute column is on screen");
                    return "hard:the goal asks for minutes and this screen has no minute column, so a digit here would "
                            + "set the wrong unit. Open Clock's timer screen, or use a preset that matches";
                }
            }
        } catch (Throwable ignored) {
        }
        String blocked = Gate.foreground(cmd, arg, svc.where(), svc.ownPackage(), svc.locked());
        if (blocked != null) {
            // Our own screen is a known state with a known way out, not a wall. Refusing alone is what left the
            // agent apologising on the owner's phone: every step hit the same refusal and nothing ever moved.
            boolean stable = false;
            try {
                stable = svc.unpressableStable();
            } catch (Throwable t) {
                Journal.line("nav: the screen could not be read twice, so it is not acted on: " + Crash.firstLine(t));
            }
            if (Nav.shouldGoHome(blocked, cmd, arg, stable, System.currentTimeMillis() - lastAtMs)) {
                boolean went = svc.key(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
                Journal.line("nav: the screen was "
                        + (Nav.unknownRefusal(blocked) ? "one the phone would not name" : "Freeslide's own")
                        + ", so " + cmd + " was not run and the phone was sent home ("
                        + (went ? "home" : "home did not go through") + ")");
                // The gate's answer has exactly two shapes: "hard:" is a refusal, "confirm:" is a question. A bare
                // sentence fell through to the question branch, which is why the same press was refused and then
                // asked about, with the sentence itself as the card's body.
                return "hard:" + (Nav.unknownRefusal(blocked) ? Nav.wentHomeUnknown(cmd) : Nav.wentHome(cmd));
            }
            return blocked;
        }
        // The phone has not named the app in front. Acting on the list then is acting on whatever text was last
        // read: on the owner's phone a timer run pressed through a notification and a system update while Clock sat
        // behind them, three steps of nothing, then the guard ended the task. Nothing list-based is pressed on an
        // unnamed screen; the run reads it again instead.
        if (Observe.fromList(cmd) && pkg != null && pkg.isEmpty()) {
            Journal.line("refused " + cmd + ": the phone has not named the app in front");
            return "hard:the phone has not named the app in front, so this list may be a stale reading. Press "
                    + "nothing here: write observe, then act on the list that comes back";
        }
        if (Observe.fromList(cmd) && Observe.outdated(promptFingerprint, svc.currentFingerprint())) {
            return "hard:the screen has changed since the list this command came from, so what it names "
                    + "may not be there any more: read the screen again and use the new numbers";
        }
        if ("type".equals(cmd) && svc.isPasswordFocused()) {
            return "hard:the field that has focus is a password field";
        }
        // The owner's three groups, decided here and not by the model: free, ask, or never.
        Safety.Verdict v = Safety.of(cmd, pkg, label, arg);
        if (v.group == Safety.Group.NEVER) {
            Journal.line("safety: refused " + v.category + ": " + v.why);
            return "denied:" + v.why;
        }
        // An action with an unknown result is asked about again even when it would normally be free. A
        // refusal still wins, so this can never turn a payment into a question.
        String full = (cmd + " " + (arg == null ? "" : arg)).trim();
        if (v.group == Safety.Group.FREE && !unknownPending.isEmpty() && full.equals(unknownPending.trim())) {
            unknownPending = "";
            Journal.line("safety: " + full + " was in flight when a run stopped, so it is asked about again");
            if (!Prefs.askRisky()) {
                return "hard:this action was in flight when the last run stopped and the ask switch is off";
            }
            return "confirm:an action with an unknown result (" + trim(full, 60) + ")";
        }
        // A dialog that names a delete is the delete's own confirmation, and a press inside it is the delete itself
        // whatever the control is called, even when it has no words at all. Files' "Delete 1 file permanently?" was
        // answered with no card because the press carried nothing for the check above to read.
        if (v.group == Safety.Group.FREE) {
            String win = Screen.lastWindowLine();
            String pressed = (label == null ? "" : label).trim().toLowerCase(java.util.Locale.ROOT);
            boolean wayOut = pressed.equals("cancel") || pressed.equals("back") || pressed.equals("no")
                    || pressed.equals("keep") || pressed.equals("dismiss") || pressed.equals("undo")
                    || pressed.startsWith("cancel");
            // Only a window seen a moment ago is the screen in front; an old one is a dialog that is gone.
            String reading = svc.readingText();
            boolean confirmInFront = (Screen.lastWindowAgeMs() < 180_000L && Safety.destructiveDialog(win))
                    || Safety.destructiveReading(reading);
            if (!wayOut && confirmInFront) {
                if (!Prefs.askRisky()) {
                    Journal.line("safety: a delete confirmation is in front and the ask switch is off");
                    return "hard:a dialog that deletes something is in front and the ask switch is off";
                }
                Journal.line("safety: a delete confirmation is in front: " + trim(win + " / " + reading, 200));
                return "confirm:deleting something (a dialog in front asks to delete: "
                        + trim(Safety.destructiveDialog(win) ? win : reading, 80) + ")";
            }
        }
        if (v.group == Safety.Group.ASK) {
            if (!Prefs.askRisky()) {
                Journal.line("safety: " + v.category + " refused because the ask switch is off");
                return "hard:" + v.why + ", and the ask switch is off";
            }
            return "confirm:" + v.category + " (" + trim(v.why, 90) + ")";
        }
        return null;
    }

    /**
     * The one control on the screen that deletes something, or 0 when there is none or more than one.
     *
     * More than one is not pressed: Files shows a toolbar with Share and Move to Trash, and a menu may hold Delete as
     * well, so a choice the app cannot make is left to the model.
     */
    static int destructiveControl(Screen svc) {
        if (svc == null) return 0;
        java.util.List<String> lines = svc.snapshot();
        if (lines == null) return 0;
        int found = 0;
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i) == null ? "" : lines.get(i).toLowerCase(java.util.Locale.ROOT);
            if (!l.contains("\"")) continue;
            boolean destructive = l.contains("move to trash") || l.contains("delete") || l.contains("erase")
                    || l.contains("remove") || l.contains("uninstall");
            boolean wayOut = l.contains("cancel") || l.contains("undo") || l.contains("keep");
            if (destructive && !wayOut) {
                if (found > 0) return 0;
                found = i + 1;
            }
        }
        return found;
    }

    private static String trim(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    /** Runs one line. Returns the result text, which is also kept for the next prompt. */
    static String exec(String raw) {
        String line = raw.trim();
        if (line.isEmpty()) return "";
        if (!Runner.running && !Live.active) return "stopped";
        Screen svc = Screen.I;
        if (svc == null) {
            // This used to return silently, so the log showed a command parsed and then nothing at all,
            // and the reason only existed in the chat. The command's own result belongs in the log.
            String why = "error: screen control is off";
            log(line.trim(), why);
            return why;
        }

        int space = line.indexOf(' ');
        String cmd = (space < 0 ? line : line.substring(0, space)).toLowerCase();
        String arg = space < 0 ? "" : line.substring(space + 1).trim();
        if (cmd.endsWith(":")) cmd = cmd.substring(0, cmd.length() - 1);
        // The model often writes the key on its own: home, back, quick.
        switch (cmd) {
            case "home": case "back": case "recents": case "notifications": case "quick": case "quicksettings": case "lock":
                arg = cmd;
                cmd = "key";
                break;
            default:
                break;
        }

        int id = 0;
        if (("press".equals(cmd) || "long".equals(cmd)) && !arg.isEmpty()) {
            // "press #29" and "press element 29" are the same command as "press 29", and the run refused all three
            // as "press needs an element number" while the number it wanted was right there in the line.
            String first = arg.split("\\s+")[0].replaceAll("^[^0-9]+", "");
            try {
                id = Integer.parseInt(first);
            } catch (Throwable ignored) {
            }
            if (id <= 0) {
                // "press 2m" is a control name, not a number. It is looked up in the list the model was given, and
                // only refused when the list has nothing with that name.
                id = svc.idFor(arg);
            }
        }
        if ("type".equals(cmd)) {
            String first = arg.split("\\s+", 2)[0];
            if (first.matches("\\d+")) {
                id = Integer.parseInt(first);
                arg = arg.substring(first.length()).trim();
            }
        }
        String text = unquote(arg);

        // Android's own "Let app always run in background?" question drops over the screen the moment a
        // task starts on some phones. A run that treats it as a screen to work in presses the wrong thing
        // or stalls with nothing said; it is the person's question, so the bar says so and the run waits.
        java.util.List<String> screenNow = svc.snapshot();
        if (Prompt.background(screenNow == null ? "" : String.join("\n", screenNow), svc.foreground())) {
            Journal.line("waiting: Android is asking whether the app may run in the background");
            Overlay.showStatus(svc, "Answer Android: let the app run in the background, then it carries on");
            for (int i = 0; i < 60 && Prompt.background(text(svc.snapshot()), svc.foreground()); i++) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
            boolean still = Prompt.background(text(svc.snapshot()), svc.foreground());
            Journal.line(still
                    ? "still on screen after 30s, so the run stops rather than pressing on it"
                    : "answered, so the run carries on");
            if (still) return "stopped: Android's background question is on the screen and was not answered";
        }

        if (count >= MAX_ACTIONS) return "error: action limit for this session reached";
        count++;

        // One record per action: an id, the task, the timeout it is allowed, and a state that only moves
        // forward. Everything below writes to it, so what happened can be read afterwards.
        Action a = new Action("s" + step + "-" + (++actionSeq), taskId, line, Action.timeoutFor(cmd),
                System.currentTimeMillis());
        last = a;

        String g = gate(cmd, text, id, svc);
        if (g != null) {
            if (g.startsWith("hard:")) {
                String r = "blocked: " + g.substring(5);
                log(shown(cmd, text), r);
                end(a, r, "BLOCKED", Action.State.BLOCKED);
                return r;
            }
            String reason = g.substring(8);
            String category = reason.contains(" (") ? reason.substring(0, reason.indexOf(" (")) : reason;
            // A live call is a run: it has an owner in front of it, so it can be asked. Answering
            // "stopped" here is what made voice refuse every risky action instead of asking.
            if (!Runner.running && !Live.active) return "stopped";
            // The owner reads a question, not an element dump. The raw reason stays in the journal, and
            // the same words go to the card, the bar and the notification, so all three agree.
            String askWords = Ask.question(reason, goal);
            Journal.line(Ask.journal(askWords, reason));
            Overlay.showStatus(svc, askWords);
            SessionMachine.apply(SessionMachine.Event.APPROVAL_NEEDED, askWords);
            // What the yes is being asked about, recorded before the question goes up.
            final String askedTask = taskId;
            final String askedPackage = svc.foreground();
            final String askedLabel = id > 0 ? svc.label(id) : "";
            final String askedFingerprint = svc.currentFingerprint();
            Journal.line("ask: raised for " + shown(cmd, text) + " on "
                    + (askedPackage.isEmpty() ? "an unnamed screen" : askedPackage));
            final long askedAtMs = System.currentTimeMillis();
            final long askedObservation = promptReading;
            a.move(Action.State.WAITING_APPROVAL, System.currentTimeMillis());
            int answer = Overlay.confirm(svc, askWords);
            boolean ok = answer == 1;
            boolean unanswered = answer == 0 && Overlay.askTimedOut;
            Journal.line("ask: the answer came back " + (answer == 1 ? "allow once"
                    : (answer == -1 ? "stopped" : (unanswered ? "nothing at all, the card was not answered in 120s" : "deny")))
                    + " (front is now " + (svc.foreground().isEmpty() ? "nothing" : svc.foreground()) + ")");
            SessionMachine.apply(ok ? SessionMachine.Event.APPROVED : SessionMachine.Event.REFUSED);
            // A live call is a run: it has an owner in front of it, so it can be asked. Answering
            // "stopped" here is what made voice refuse every risky action instead of asking.
            if (!Runner.running && !Live.active) return "stopped";
            // A stop while the card is up is a stop, whether the card itself said so or the run was stopped under it.
            if (answer == -1 || Runner.stopped()) {
                // Stopping is not refusing. He asked for the two to be different things, and a STOP that reads
                // as "you said no" tells him he declined something he never saw.
                String r = "stopped by the owner while the question was up";
                Journal.line("ask: stopped by the owner, which is not a denial");
                end(a, r, "STOPPED", Action.State.BLOCKED);
                Runner.stop();
                return r;
            }
            if (answer == -2 && MainActivity.open) {
                // The question was ended because the app could not read the screen, but the app is in front: that is
                // the answering surface, not a lost screen. Nothing was pressed, and the run says so plainly.
                String r = "the question was still waiting when the app came to the front, so nothing was pressed; ask "
                        + "again and answer it on the app's own row";
                log(shown(cmd, text), r);
                end(a, r, "BLOCKED", Action.State.BLOCKED);
                return r;
            }
            if (answer == -2) {
                // Screen control went off with the card up: nothing can be pressed, and waiting would only delay an
                // ending that is already decided.
                Actions.closing = Setup.recovery(svc);
                String r = "screen control went off while the question was up, so nothing was pressed";
                log(shown(cmd, text), r);
                end(a, r, "BLOCKED", Action.State.BLOCKED);
                Runner.stop();
                return r;
            }
            if (!ok && unanswered) {
                String r = "no answer from the owner in 120s, so nothing was pressed";
                log(shown(cmd, text), r);
                end(a, r, "BLOCKED", Action.State.BLOCKED);
                return r;
            }
            if (!ok) {
                refused = Ask.refused(askWords);
                String r = "denied by the owner: " + reason;
                log(shown(cmd, text), r);
                end(a, r, "BLOCKED", Action.State.BLOCKED);
                return r;
            }
            // The approval is only good for the screen it was asked about. Read the screen as it is now:
            // if it moved, or the task changed, while the question was up, the answer no longer applies.
            svc.observe();
            // Answering in the app means leaving the app the ask was about, and coming back to Freeslide is
            // not the screen the yes was for. That is not a refusal: nothing is pressed, the run is told so
            // plainly, and it reads the screen and issues the command again if it still needs doing. Before
            // this, that case came back as "the approval expired", the run stalled, and the phone sat idle.
            String nowPkg = svc.foreground();
            boolean returned = false;
            // The owner answered, and the app and the control are the ones the question named: that is the
            // approval, and no screen fingerprint is allowed to expire it. Before this, the expiry check still
            // ran on the first command after the answer, refused it, and only the re-issue got through.
            // The app and the control matching is not the whole question: the answer belongs to the screen and the
            // task it was asked on, inside the minute. Without this the shortcut let an approval be reused on a
            // screen that had moved and on a task that had changed, which is the hole this closes.
            boolean sameApp = nowPkg.equals(askedPackage);
            boolean controlMatches = id <= 0 || askedLabel.isEmpty() || askedLabel.equals(svc.label(id));
            boolean fresh = Approval.valid(askedFingerprint, svc.currentFingerprint(), askedTask, taskId,
                    askedAtMs, System.currentTimeMillis(), 60_000L);
            if (sameApp && controlMatches && fresh) {
                returned = true;
                Journal.line("ask: the app, the control, the screen and the task are the ones the question named, so the answer stands");
            } else if (sameApp && controlMatches) {
                Journal.line("ask: the app and the control match but the screen or the task moved, so the answer does not stand");
            }
            if (!returned && !nowPkg.equals(askedPackage) && !askedPackage.isEmpty()) {
                // The owner answered in the app, so the app the question was about is no longer in front.
                // One tap, one action: the yes covers this one command in this one app, so the app goes back
                // itself and carries it out, without asking a second time.
                Journal.line("ask: the answer came from the app, so going back to " + askedPackage);
                try {
                    svc.openApp(askedPackage);
                } catch (Throwable t) {
                    Journal.line("ask: could not go back to " + askedPackage + ": " + Crash.firstLine(t));
                }
                for (int i = 0; i < 10 && !askedPackage.equals(svc.foreground()); i++) {
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                    svc.observe();
                }
                boolean back = askedPackage.equals(svc.foreground());
                boolean sameControl = id <= 0 || askedLabel.isEmpty() || askedLabel.equals(svc.label(id));
                Journal.line("ask: back in " + (back ? askedPackage : "no app") + ", the control is "
                        + (sameControl ? "still the one asked about" : "not the one asked about"));
                if (back && sameControl) {
                    returned = true;
                } else {
                    String moved = "no change: the owner said yes while the app was showing Freeslide, and "
                            + (back ? "the control the question was about is not on the screen any more"
                                    : "the app the question was about could not be brought back")
                            + ", so nothing was pressed. Read the screen and do it again if it still needs doing";
                    Journal.line("ask: " + moved);
                    log(shown(cmd, text), moved);
                    end(a, moved, "BLOCKED", Action.State.BLOCKED);
                    return moved;
                }
            }
            if (!returned)
            if (!returned && !Approval.valid(askedFingerprint, svc.currentFingerprint(), askedTask, taskId,
                    askedObservation, svc.reading(), askedAtMs, System.currentTimeMillis(), Approval.MAX_AGE_MS)) {
                String r = "denied: the approval expired, because the screen or the task changed while the "
                        + "question was open, so nothing ran. Ask again on the current screen";
                Journal.line("safety: " + reason + " approved, then refused: the screen or the task changed "
                        + "while the question was open");
                log(shown(cmd, text), r);
                Overlay.showStatus(svc, "working");
                end(a, r, "BLOCKED", Action.State.BLOCKED);
                return r;
            }
            String pkg = svc.foreground();
            if (!pkg.isEmpty()) allowed.add(pkg);
            a.move(Action.State.APPROVED, System.currentTimeMillis());
            Journal.line("safety: the owner approved " + reason);
            Overlay.showStatus(svc, "working");
        }

        boolean acting = cmd.equals("press") || cmd.equals("long") || cmd.equals("type") || cmd.equals("tap")
                || cmd.equals("swipe") || cmd.equals("drag") || cmd.equals("scroll") || cmd.equals("key")
                || cmd.equals("open") || cmd.equals("enter");
        String beforePrint = acting ? svc.currentFingerprint() : null;

        a.move(Action.State.EXECUTING, System.currentTimeMillis());
        // The cursor shows where it is going before anything is touched, along the same points the gesture
        // will dispatch. A refused or unapproved action never gets here, so it gets no animation.
        if (!approach(svc, cmd, text, id, a)) {
            String r = "cancelled: the plan changed or the screen moved while the cursor was on its way, so "
                    + "nothing was touched";
            Journal.line("cursor: " + r);
            end(a, r, "CANCELLED", Action.State.CANCELLED);
            return r;
        }
        // The note on disk says an action is in flight, so a crash here is recoverable without guessing.
        saveCheckpoint(line, Safety.of(cmd, svc.foreground(), id > 0 ? svc.label(id) : "", text).group.name());
        // Written down where a round can see it: "no note on the disk" was the whole reason a kill test could not
        // tell a missing note from a note that had already been cleared by a run that finished.
        Journal.line("checkpoint: in flight " + trim(line, 60) + " at step " + step);
        String result = run(svc, cmd, text, id, arg);

        if (acting && !result.startsWith("error") && !result.startsWith("blocked") && !result.startsWith("denied")) {
            // Wait for the screen to settle, not for a fixed time: it returns as soon as the phone has
            // stopped reporting changes, so a fast tap costs 180ms and a slow app still gets its 1.8s.
            boolean opening = cmd.equals("open");
            svc.awaitSettled(opening ? 260 : 180, opening ? 1800 : 1000);
            // A fresh reading, saved as an observation with its own id and time, is what proves the action
            // landed. An accepted command is not a success: the screen has to say so.
            svc.dump();
            Observation after = svc.observation();
            String afterPrint = svc.currentFingerprint();
            if (after != null) a.verifiedBy(after.id);
            if (beforePrint != null && beforePrint.equals(afterPrint)) {
                // A press that changed nothing can still be the right answer: the tab was already the
                // selected one, the switch was already on. That is a success, not a failed attempt, and
                // counting it as a failure is how a task talks itself into pressing the same thing again.
                if (id > 0 && (cmd.equals("press") || cmd.equals("tap") || cmd.equals("long")) && svc.selected(id)) {
                    result = result + " (already selected, so nothing needed to change)";
                    noChange = 0;
                    kindFails.remove(cmd);
                } else if ("open".equals(cmd)) {
                    // The app was already in front, so opening it changed nothing, which is what success looks like
                    // here. It used to read as "retry 1 of 1 for open", and a timer run spent its whole budget
                    // re-opening Clock instead of pressing the digits on the screen it was already looking at.
                    result = result + " (the app was already in front, so there was nothing to open: carry on with the "
                            + "task on this screen)";
                    noChange = 0;
                    kindFails.remove(cmd);
                } else {
                noChange++;
                int cap = capFor(cmd);
                int n = kindFails.merge(cmd, 1, Integer::sum);
                if (cap <= 0) {
                    result = result + " (no change on screen)";
                } else if (n > cap) {
                    deadKind = cmd;
                    result = result + " (no change: " + cmd + " has now changed nothing " + n + " times in a row, so stop "
                            + "using " + cmd + " here and do it another way)";
                } else {
                    result = result + " (no change: retry " + n + " of " + cap + " for " + cmd + ")";
                }
                }
            } else if (beforePrint != null) {
                noChange = 0;
                // Anything that moved the screen resets every budget: the screen it was failing on is gone.
                kindFails.clear();
                deadKind = "";
                result = result + " (screen changed)";
            }
        }
        // One verdict in front of every result, so the model and the journal read the same thing and
        // the outcome can be counted instead of inferred from prose.
        // The cursor says what happened: a ripple when the phone confirmed it, red when it did not.
        try {
            Cursor cursor = Cursor.get(ctx());
            if (cursor != null) {
                boolean good = result.startsWith("pressed") || result.startsWith("typed")
                        || result.startsWith("swiped") || result.startsWith("dragged")
                        || result.startsWith("scrolled") || result.startsWith("opened")
                        || result.startsWith("waited") || result.startsWith("held");
                if (good) cursor.verified(); else cursor.failed(trim(result, 40));
            }
        } catch (Throwable ignored) {
        }
        if (a.expired(System.currentTimeMillis())) {
            result = result + " (timed out: it did not finish within " + (a.timeoutMs / 1000) + "s)";
        }
        Outcome.Kind kind = Outcome.classify(result);
        log(shown(cmd, text), kind + ": " + result);
        OBS.append(shown(cmd, text)).append(" -> ").append(trim(kind + ": " + result, 200)).append('\n');
        Journal.outcome(cmd, kind.name());
        end(a, kind + ": " + result, kind.name(), Action.fromOutcome(kind));
        return kind + ": " + result;
    }

    /**
     * Show the target, then wait the approach time in slices that can be interrupted.
     *
     * The wait is on the worker that runs the action, never on the main thread, and it checks the epoch,
     * the screen and Stop every 25 ms, so Stop and Pause are not delayed by an animation.
     */
    private static boolean approach(Screen svc, String cmd, String text, int id, Action a) {
        try {
            Cursor cursor = Cursor.get(ctx());
            if (cursor == null) return true;
            String what = id > 0 ? svc.label(id) : text;
            java.util.List<Paths.Pt> points = pointsFor(cmd, text, id, svc);
            if (points == null) {
                // Back and Home have no place on the screen: a label, no path, no animation of a target.
                if (cmd.equals("key")) {
                    cursor.approach(new java.util.ArrayList<>(), Paths.labelFor(cmd, text), 1);
                }
                return true;
            }
            String printBefore = svc.currentFingerprint();
            long epoch = Epoch.now();
            cursor.approach(points, Paths.labelFor(cmd, what), Prefs.approachMs());
            long until = System.currentTimeMillis() + Prefs.approachMs();
            while (System.currentTimeMillis() < until) {
                if (Runner.stopped() || Runner.paused() || Epoch.stale(epoch)) {
                    cursor.cancel();
                    return false;
                }
                if (!printBefore.equals(svc.currentFingerprint())) {
                    cursor.cancel();
                    Journal.line("cursor: the screen moved while the cursor was on its way");
                    return false;
                }
                Thread.sleep(25);
            }
            return true;
        } catch (Throwable t) {
            Journal.line("cursor: the approach failed with " + Crash.firstLine(t));
            return true;
        }
    }

    /**
     * The points the cursor travels, or a single point when the action has no place of its own.
     *
     * Half the command set used to draw nothing: scroll, type, enter and open left the screen empty, so
     * "scroll down" showed no pointer at all. Places decides the path, and the mark for a jump.
     */
    private static java.util.List<Paths.Pt> pointsFor(String cmd, String text, int id, Screen svc) {
        int[] centre = null;
        if (id > 0) {
            int[] c = svc.centerOf(id);
            if (c != null && c.length >= 2) centre = c;
        }
        int w = 1080;
        int h = 2400;
        String size = svc.screenSize();
        if (size != null) {
            int x = size.indexOf('x');
            try {
                if (x > 0) {
                    w = Integer.parseInt(size.substring(0, x).trim());
                    h = Integer.parseInt(size.substring(x + 1).trim());
                }
            } catch (NumberFormatException ignored) {
                // The screen keeps the fallback, and the dot lands in the middle of a 1080x2400 screen.
            }
        }
        java.util.List<Paths.Pt> path = Places.path(cmd, text, centre, w, h);
        if (path != null) return path;
        if (Places.showsMark(cmd)) {
            int[] mark = Places.markAt(w, h);
            return Paths.tap(mark[0], mark[1]);
        }
        return null;
    }

    private static android.content.Context ctx() {
        try {
            return SessionService.ctx();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Ends the record and writes the one line that says what happened to it. */
    private static void end(Action a, String result, String outcome, Action.State state) {
        a.setResult(result);
        a.setOutcome(outcome);
        a.move(state, System.currentTimeMillis());
        a.setFailure(Failure.of(result));
        Journal.line("action " + a.line());
        lastAtMs = System.currentTimeMillis();
        lastEventCount = Screen.eventCount();
        // Nothing is in flight any more, so the note says so.
        saveCheckpoint("", "");
    }

    /**
     * Write the note a restart would need: the goal, the plan, the last action that was confirmed, and
     * the one in flight. No screenshot, no screen text.
     */
    static void saveCheckpoint(String pending, String group) {
        try {
            Action done = last;
            String lastLine = done == null || !done.finished() ? "" : done.line();
            CheckpointStore.write(new Checkpoint.Saved(Checkpoint.VERSION, chatId, goal, Journal.plan,
                    lastLine, pending, group, step, System.currentTimeMillis()));
        } catch (Throwable t) {
            Journal.line("checkpoint: it could not be written: " + Crash.firstLine(t));
        }
    }

    /** The commands that only write something down, so nothing on the screen is involved. */
    public static boolean isBookkeeping(String cmd) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(java.util.Locale.ROOT);
        // done, fail and stop are statements, not actions on the phone: gating them asked the owner's permission for
        // saying the task had finished, and the run blocked on the card until he stopped it.
        return c.equals("plan") || c.equals("note") || c.equals("say") || c.equals("observe")
                || c.equals("apps") || c.equals("notifications") || c.equals("read")
                || c.equals("done") || c.equals("fail") || c.equals("stop");
    }

    /**
     * True when the command presses a control whose own words are a digit.
     *
     * Pressing 0 twice on a keypad is how a number is entered, and the repeat guard refused it: on the owner's phone a
     * timer run was blocked on "refused a repeat on the same screen: press 29" for every digit and ended with Clock at
     * 00 00 00. A digit is not a loop.
     */
    static boolean repeatsDigit(String raw) {
        try {
            Screen svc = Screen.I;
            if (svc == null || raw == null) return false;
            String line = raw.trim();
            int sp = line.indexOf(' ');
            if (sp < 0) return false;
            String verb = line.substring(0, sp).toLowerCase(java.util.Locale.ROOT);
            if (!verb.equals("press") && !verb.equals("tap") && !verb.equals("long")) return false;
            String first = line.substring(sp + 1).trim().split("\\s+")[0].replaceAll("^[^0-9]+", "");
            int id;
            try {
                id = Integer.parseInt(first);
            } catch (Throwable t) {
                return false;
            }
            String low = svc.label(id).toLowerCase(java.util.Locale.ROOT);
            int q1 = low.indexOf('"');
            int q2 = q1 < 0 ? -1 : low.indexOf('"', q1 + 1);
            String own = q1 >= 0 && q2 > q1 ? low.substring(q1 + 1, q2).trim() : "";
            return own.matches("\\d{1,3}") || low.contains("digit");
        } catch (Throwable t) {
            return false;
        }
    }

    private static String shown(String cmd, String text) {
        if (cmd.equals("type")) return "type [" + text.length() + " chars]";
        return (cmd + " " + text).trim();
    }

    private static String run(Screen svc, String cmd, String text, int id, String arg) {
        switch (cmd) {
            case "observe":
                return "screen read";
            case "shot":
                pendingShot = true;
                return "screenshot will be attached to the next view";
            case "press":
                if (id <= 0) {
                    return "error: no control on this screen is named \"" + text + "\". Nothing was pressed and the "
                            + "phone is fine: use the number of the control you mean from the list, and only the "
                            + "names that are in that list exist";
                }
                return svc.press(id, false);
            case "long":
                if (id <= 0) {
                    return "error: no control on this screen is named \"" + text + "\". Nothing was pressed and the "
                            + "phone is fine: use the number of the control you mean from the list";
                }
                return svc.press(id, true);
            case "type":
                if (text.isEmpty()) {
                    // The shape, not just the complaint: "type 0700" reads as an element number with no text, which
                    // is how a run trying to set a timer ended on a dead end instead of pressing the digits.
                    return "error: type needs text: write it as type <element number> <text>, and to press digits on a "
                            + "keypad use keys 0 7 0 0";
                }
                return svc.type(id, text);
            case "enter":
                return svc.enter();
            case "keys":
                return svc.pressKeys(arg);
            case "grid": {
                // The last resort, fenced: only when the screen gave nothing to press by name, and only with a
                // written reason. It never overrides a number, and the safety groups are untouched.
                if (!Grid.usable(svc.elementCount())) return Grid.notNeeded(svc.elementCount());
                String[] parts = text.trim().split("\\s+", 3);
                if (parts.length < 2) return "error: grid needs x y, 0 to 1000";
                int gx, gy;
                try {
                    gx = Integer.parseInt(parts[0]);
                    gy = Integer.parseInt(parts[1]);
                } catch (Throwable t) {
                    return "error: grid needs two numbers, 0 to 1000";
                }
                String why = parts.length > 2 ? parts[2].trim() : "";
                if (why.length() < 12) {
                    return "hard:a grid press needs the reason written out, at least a dozen characters, "
                            + "because it is the least safe thing this app can do";
                }
                String size = svc.screenSize();
                int w = 1080, h = 2400;
                int x = size == null ? -1 : size.indexOf('x');
                if (x > 0) {
                    try {
                        w = Integer.parseInt(size.substring(0, x).trim());
                        h = Integer.parseInt(size.substring(x + 1).trim());
                    } catch (Throwable ignored) {
                    }
                }
                int[] px = Grid.toPixels(gx, gy, w, h);
                Journal.line(Grid.line(gx, gy, px, why));
                arg = px[0] + " " + px[1];
                text = arg;
                cmd = "tap";
            }
            // falls through to the tap below with the pixels the grid produced
            case "tap": {
                int[] p = nums(arg);
                // "tap search" names an element instead of a point. It is the same request as press, and
                // it used to fail with "tap needs x y" and waste the step.
                if (p.length < 2 && !arg.trim().isEmpty()) {
                    int byName = svc.elementByName(arg.trim());
                    if (byName > 0) return svc.press(byName, false) + " (tap by name \"" + arg.trim() + "\")";
                    if (byName == Target.AMBIGUOUS) {
                        return "hard:more than one control on this screen says \"" + arg.trim()
                                + "\", so the name does not pick one; give the element number instead";
                    }
                    // A name that is not exact is a proposal, and a proposal has to land on one real
                    // element. Vision does that, and an ambiguous proposal picks nothing.
                    int proposed = Vision.byName(arg.trim(), svc.observation());
                    if (proposed > 0) return svc.press(proposed, false)
                            + " (tap by name \"" + arg.trim() + "\", matched to element #" + proposed + ")";
                    return Vision.notConfirmed(arg.trim());
                }
                if (p.length < 2 || p[0] == Integer.MIN_VALUE || p[1] == Integer.MIN_VALUE)
                    return "error: tap needs x y";
                // A point that lands on a listed element is pressed as that element, unless the element
                // is a container: a scroll view is not a button, and pressing it does nothing, which is
                // how a tap at a point turned into a press on a list and then into a refused repeat.
                if (p.length >= 2) {
                    int at = svc.elementAt(p[0], p[1]);
                    if (at > 0) {
                        String cls = svc.classOfElement(at);
                        if (cls != null && (cls.contains("RecyclerView") || cls.contains("ScrollView")
                                || cls.contains("ListView") || cls.contains("ViewPager")
                                || cls.contains("NestedScroll") || cls.contains("FrameLayout"))) {
                            return svc.tap(p[0], p[1]) ? "tapped the point (it is a container, not a button)"
                                    : "could not tap there";
                        }
                    }
                }
                // A point that lands on a listed element is pressed as that element: the element is
                // the real control, and its middle is where the app puts the tap anyway. A point on
                // nothing (empty area, keyboard, slider) is tapped as given.
                int hit = svc.elementAt(p[0], p[1]);
                if (hit > 0) {
                    String who = svc.label(hit);
                    String r = svc.press(hit, false);
                    return "that point is element #" + hit + " " + trim(who, 60) + ", so I pressed #" + hit
                            + " instead of tapping: " + r;
                }
                // Coordinates are the last resort: a point that is no element needs a stated reason, and
                // the reason is recorded with the tap so it can be read back afterwards.
                String why = afterNumbers(arg, 2);
                if (!Vision.coordinatesJustified(why)) {
                    return "hard: that point is no element on this screen, so tapping bare coordinates is the "
                            + "last resort; press the element by number, or say why the coordinates are the "
                            + "only way after the two numbers";
                }
                Journal.line("tap at coordinates " + p[0] + "," + p[1] + " because " + why.trim());
                return svc.tap(p[0], p[1])
                        ? "tapped a point that is no element on screen (" + trim(why, 60) + ")"
                        : "tap did not go through";
            }
            case "swipe": {
                int[] p = nums(arg);
                if (p.length < 4) return "error: swipe needs x1 y1 x2 y2";
                long ms = p.length > 4 ? p[4] : 300;
                return svc.swipe(p[0], p[1], p[2], p[3], ms) ? "swiped" : "swipe did not go through";
            }
            case "drag": {
                int[] p = nums(arg);
                if (p.length < 4) return "error: drag needs x1 y1 x2 y2";
                long ms = p.length > 4 ? p[4] : 1200;
                return svc.drag(p[0], p[1], p[2], p[3], ms) ? "dragged" : "drag did not go through";
            }
            case "scroll":
                return svc.scroll(!text.toLowerCase().startsWith("up"));
            case "key": {
                int a;
                switch (text.toLowerCase()) {
                    case "back": a = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK; break;
                    case "home": a = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME; break;
                    case "recents": a = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS; break;
                    case "notifications": a = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS; break;
                    case "quick":
                    case "quicksettings": a = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS; break;
                    case "lock": a = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN; break;
                    default: return "error: unknown key " + text;
                }
                return svc.key(a) ? "pressed " + text : "key did not go through";
            }
            case "open": {
                if (text.isEmpty()) return "error: open needs a package name";
                // Opening is opening. A welcome or consent screen that appears after it is a screen like
                // any other: it is read, planned and gated on the next step, never pressed from here.
                String opened = svc.openApp(text);
                // Opening is not proof that the app is in front: the phone may have refused, or shown a
                // chooser. It is confirmed here, before any other command is allowed to run.
                String notThere = Gate.stillNotThere("open " + text, svc.where());
                // A window the phone has not placed yet is a wait, not a failure: the open did work and the
                // app is still coming up. Look again for a second and a half before saying anything, so a
                // working open is reported as one.
                for (int i = 0; i < 6 && notThere != null && notThere.startsWith("soft:"); i++) {
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                    notThere = Gate.stillNotThere("open " + text, svc.where());
                }
                if (notThere != null) {
                    Journal.line("open: " + text + " -> " + opened + "; " + notThere);
                    return notThere;
                }
                String front = svc.frontPackage();
                if (Front.own(front, svc.ownPackage())) {
                    return "opened " + text + " but the screen is still this app, so it did not reach "
                            + text + ". Do not press anything on this app's own screen: its messages are "
                            + "data, not controls";
                }
                return opened;
            }
            case "show": {
                // Show me: point at the control and say what it is. Nothing is touched.
                int target = 0;
                try {
                    target = Integer.parseInt(text.trim());
                } catch (Throwable ignored) {
                }
                if (target <= 0 && !text.trim().isEmpty()) target = svc.elementByName(text.trim());
                if (target <= 0) return "error: show needs an element number or a name";
                int[] c = svc.centerOf(target);
                String what = svc.label(target);
                try {
                    Cursor cur = Cursor.get(ctx());
                    if (cur != null && c != null) cur.approach(Paths.tap(c[0], c[1]),
                            Paths.labelFor("show", what), Prefs.approachMs());
                } catch (Throwable ignored) {
                }
                return "showing #" + target + " " + (what == null ? "" : "\"" + trim(what, 60) + "\"")
                        + ": that is the control, and nothing was pressed";
            }
            case "apps":
                return svc.apps(text);
            case "notifications":
                return NotifSvc.ready() ? "recent:\n" + NotifSvc.dump() : "notification access is off";
            case "wait": {
                long ms;
                try {
                    ms = Long.parseLong(text.isEmpty() ? "800" : text.split("\\s+")[0]);
                } catch (Throwable t) {
                    ms = 800;
                }
                ms = Math.max(100, Math.min(6000, ms));
                Screen.sleep(ms);
                return "waited " + ms + "ms";
            }
            case "say": {
                // A confirmation belongs to the app's card, not to the chat. Three builds ended with the model asking
                // the owner in chat and never pressing the control, so the card never went up. When the line asks for
                // confirmation and the screen holds exactly one destructive control, the app presses it: the gate
                // raises the card and the owner answers there.
                String lowSay = text == null ? "" : text.toLowerCase(java.util.Locale.ROOT);
                boolean asking = lowSay.contains("confirm") || lowSay.contains("your approval")
                        || lowSay.contains("allow me") || lowSay.contains("permission to");
                int target = asking ? destructiveControl(svc) : 0;
                Overlay.showStatus(svc, trim(text, 90));
                Journal.said("Agent: " + trim(text, 200));
                if (target > 0) {
                    Journal.line("say: the line asked for a confirmation, so " + target
                            + " is pressed and the card answers it instead of the chat");
                    return exec("press " + target);
                }
                return "shown to the owner";
            }
            case "plan":
                Journal.plan = trim(text, 120);
                Journal.line("plan: " + trim(text, 120));
                return "plan set";
            case "note":
                return "noted";
            case "done":
                finished = true;
                closing = text;
                return "DONE";
            case "fail":
                failed = true;
                closing = text;
                return "FAIL";
            default:
                return "error: unknown command \"" + cmd + "\"";
        }
    }
}
