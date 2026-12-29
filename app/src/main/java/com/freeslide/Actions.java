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
    /**
     * The owner's yes, kept against the exact action rather than a category.
     *
     * Approving a send used to approve every send for the rest of the run, so the card that asked about
     * one message covered a delete two steps later if both were in the same category. The key is the
     * category plus the command and its target, so a yes covers that one press and nothing else.
     */
    private static final Set<String> approvedActions = new HashSet<>();

    private static String approvalKey(String category, String cmd, String text) {
        return category + "|" + cmd + "|" + (text == null ? "" : text.trim());
    }
    /** Which reading of the screen the list the model is working from belongs to. */
    static volatile long promptReading = 0;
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
        approvedActions.clear();
        firstApp = true;
    }

    private static String unquote(String s) {
        String t = s.trim();
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1);
        return t;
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

    private static void log(String shown, String result) {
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
        // A number only means what it meant on the reading of the screen it came from. If the screen
        // has been read again since, the number may point at something else now.
        if (id > 0 && svc.readingIsStale(promptReading)) {
            return "hard:the screen was read again since that list (it was reading " + promptReading
                    + ", the screen is reading " + svc.reading() + "), so use the new numbers";
        }
        if ("type".equals(cmd) && svc.isPasswordFocused()) {
            return "hard:the field that has focus is a password field";
        }
        // The app's own refusal, made before the text goes anywhere. The instructions to the model
        // say not to type these, but instructions are not a boundary: this is.
        if ("type".equals(cmd)) {
            Sensitive.Kind kind = Sensitive.classify(arg, label);
            if (kind != Sensitive.Kind.NONE) {
                Journal.line("refused to type: " + Sensitive.why(kind));
                return "hard:" + Sensitive.why(kind);
            }
        }
        if ("type".equals(cmd) && id > 0 && label.toLowerCase().contains("password")) {
            return "hard:element #" + id + " is a password field";
        }
        boolean acts = cmd.equals("press") || cmd.equals("long") || cmd.equals("tap") || cmd.equals("type")
                || cmd.equals("enter");
        if (!acts) return null;
        Guard.Decision d = Guard.check(label, pkg);
        // The one refusal that is not a question. It is checked before the owner's approval and before
        // the model's own judgement, so nothing in this run can turn it into a yes.
        if (d.verdict == Guard.Verdict.DENY) {
            Journal.line("guard: denied " + d.category + " (" + trim(d.what, 60) + ")");
            return "denied:moving money from the phone is refused by the app itself, not by the model"
                    + " (the control says \"" + trim(d.what, 40) + "\"). No approval in this run changes"
                    + " that: tell the owner this one is his to do.";
        }
        // The app's own policy runs even when the gate's words say nothing: a press in a chat app is a
        // send whatever the button is called, and the owner's yes is what makes it happen.
        Policy.Act act = Policy.of(cmd, pkg, label);
        String policyKey = approvalKey(Policy.category(act), cmd, arg);
        if (Policy.mustAsk(act) && !approvedActions.contains(policyKey)) {
            if (!Prefs.askRisky()) {
                return "hard:" + Policy.why(act, label) + ", and the ask switch is off";
            }
            return "confirm:" + Policy.category(act) + " (" + trim(Policy.why(act, label), 60)
                    + "). Allow it for this session?";
        }
        if (d.verdict == Guard.Verdict.OK) return null;
        if (approvedActions.contains(approvalKey(d.category, cmd, arg))) return null;
        if (!Prefs.askRisky()) {
            return "hard:" + d.category + " is blocked (" + trim(d.what, 50) + ") and the ask switch is off";
        }
        return "confirm:" + d.category + " (" + trim(d.what, 50) + "). Allow it for this session?";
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

        // A first-run or consent screen is not the task and not a failure: clear it before anything else.
        String cleared = svc.clearSetupScreen();
        if (!cleared.isEmpty()) {
            log(line.trim(), cleared);
            return cleared;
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
            try {
                id = Integer.parseInt(arg.split("\\s+")[0]);
            } catch (Throwable ignored) {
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

        if (count >= MAX_ACTIONS) return "error: action limit for this session reached";
        count++;

        String g = gate(cmd, text, id, svc);
        if (g != null) {
            if (g.startsWith("hard:")) {
                String r = "blocked: " + g.substring(5);
                log(shown(cmd, text), r);
                return r;
            }
            String reason = g.substring(8);
            String category = reason.contains(" (") ? reason.substring(0, reason.indexOf(" (")) : reason;
            // A live call is a run: it has an owner in front of it, so it can be asked. Answering
            // "stopped" here is what made voice refuse every risky action instead of asking.
            if (!Runner.running && !Live.active) return "stopped";
            Overlay.showStatus(svc, "waiting for you");
            SessionMachine.apply(SessionMachine.Event.APPROVAL_NEEDED, reason);
            boolean ok = Overlay.confirm(svc, reason);
            SessionMachine.apply(ok ? SessionMachine.Event.APPROVED : SessionMachine.Event.REFUSED);
            // A live call is a run: it has an owner in front of it, so it can be asked. Answering
            // "stopped" here is what made voice refuse every risky action instead of asking.
            if (!Runner.running && !Live.active) return "stopped";
            if (!ok) {
                String r = "denied by the owner: " + reason;
                log(shown(cmd, text), r);
                return r;
            }
            String pkg = svc.foreground();
            if (!pkg.isEmpty()) allowed.add(pkg);
            approvedActions.add(approvalKey(category, cmd, text));
            Overlay.showStatus(svc, "working");
        }

        boolean acting = cmd.equals("press") || cmd.equals("long") || cmd.equals("type") || cmd.equals("tap")
                || cmd.equals("swipe") || cmd.equals("drag") || cmd.equals("scroll") || cmd.equals("key")
                || cmd.equals("open") || cmd.equals("enter");
        String before = acting ? svc.signature() : null;

        String result = run(svc, cmd, text, id, arg);

        if (acting && !result.startsWith("error") && !result.startsWith("blocked") && !result.startsWith("denied")) {
            // Wait for the screen to settle, not for a fixed time: it returns as soon as the phone has
            // stopped reporting changes, so a fast tap costs 180ms and a slow app still gets its 1.8s.
            boolean opening = cmd.equals("open");
            svc.awaitSettled(opening ? 260 : 180, opening ? 1800 : 1000);
            String after = svc.signature();
            if (before != null && before.equals(after)) {
                // A press that changed nothing can still be the right answer: the tab was already the
                // selected one, the switch was already on. That is a success, not a failed attempt, and
                // counting it as a failure is how a task talks itself into pressing the same thing again.
                if (id > 0 && (cmd.equals("press") || cmd.equals("tap") || cmd.equals("long")) && svc.selected(id)) {
                    result = result + " (already selected, so nothing needed to change)";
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
            } else if (before != null) {
                noChange = 0;
                // Anything that moved the screen resets every budget: the screen it was failing on is gone.
                kindFails.clear();
                deadKind = "";
                result = result + " (screen changed)";
            }
        }
        // One verdict in front of every result, so the model and the journal read the same thing and
        // the outcome can be counted instead of inferred from prose.
        Outcome.Kind kind = Outcome.classify(result);
        log(shown(cmd, text), kind + ": " + result);
        OBS.append(shown(cmd, text)).append(" -> ").append(trim(kind + ": " + result, 200)).append('\n');
        Journal.outcome(cmd, kind.name());
        return kind + ": " + result;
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
                if (id <= 0) return "error: press needs an element number";
                return svc.press(id, false);
            case "long":
                if (id <= 0) return "error: long needs an element number";
                return svc.press(id, true);
            case "type":
                if (text.isEmpty()) return "error: type needs text";
                return svc.type(id, text);
            case "enter":
                return svc.enter();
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
                    return "no element on this screen is called \"" + arg.trim() + "\"; read the screen and name it by number";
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
                return svc.tap(p[0], p[1]) ? "tapped a point that is no element on screen" : "tap did not go through";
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
                String opened = svc.openApp(text);
                // An app that has just opened may put a welcome or consent screen in front of the task.
                // Checked here, right after the open, and again before every command below.
                String cleared = svc.clearSetupScreen();
                return cleared.isEmpty() ? opened : opened + "\n" + cleared;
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
            case "say":
                Overlay.showStatus(svc, trim(text, 90));
                Journal.said("Agent: " + trim(text, 200));
                return "shown to the owner";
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
