package com.freeslide;

/**
 * The one place a call's state lives. Everything the call screen shows is derived from this, and
 * every change goes through {@link #apply}, so there is no second copy of the truth to drift.
 *
 * The states are the ones a person experiences, not the ones the code happens to have:
 *
 *   SETUP            something is missing, and the screen says what and offers the fix
 *   NEEDS_PERMISSION the phone has not given the microphone yet
 *   READY            everything is in place and nothing is running
 *   CONNECTING       the session is being opened
 *   LISTENING        the session is open and it is his turn to talk
 *   WORKING          the model is acting on the phone
 *   WAITING_APPROVAL it asked to do something that sends, pays or deletes, and it is waiting for him
 *   PAUSED           the call is still connected but not listening or acting
 *   ENDED            the call is over, by his end or the other end
 *   ERROR            it stopped because something is wrong, and there is a code to act on
 */
public final class SessionMachine {

    public enum State { SETUP, NEEDS_PERMISSION, READY, CONNECTING, LISTENING, WORKING, WAITING_APPROVAL, PAUSED, ENDED, ERROR }

    public enum Event {
        MISSING_SETUP,        // something the call needs is not in place
        MICROPHONE_ASKED,     // the phone is asking for the microphone now
        MICROPHONE_ANSWERED,  // the phone answered the microphone question
        START,                // open the session
        CONNECTED,            // the session is open
        SPEECH_STARTED,       // he started talking: it is his turn, not the model's
        THINKING,             // the model is acting on the phone
        APPROVAL_NEEDED,      // it is waiting for his yes
        APPROVED,             // he said yes
        REFUSED,              // he said no
        PAUSE,                // hold the call open but stop listening
        RESUME,               // listen again
        END,                  // he ended it
        FAILED                // something broke, and there is a reason
    }

    /** What changed, for the screen to render. */
    public static final class Snapshot {
        public final State state;
        /** One short line under the state: what is happening, in his words. */
        public final String line;
        /** Only set in ERROR: the code from Errors, and the reason in plain words. */
        public final String code;
        public final String reason;
        /** True while the timer should run. */
        public final boolean timing;

        Snapshot(State state, String line, String code, String reason) {
            this.state = state;
            this.line = line == null ? "" : line;
            this.code = code == null ? "" : code;
            this.reason = reason == null ? "" : reason;
            this.timing = state == State.LISTENING || state == State.WORKING || state == State.WAITING_APPROVAL;
        }
    }

    public interface Listener {
        void onSession(Snapshot s);
    }

    private static volatile Snapshot current = new Snapshot(State.READY, "Ready when you are.", "", "");
    private static volatile Listener listener;

    private SessionMachine() {
    }

    public static Snapshot current() {
        return current;
    }

    public static void listen(Listener l) {
        listener = l;
        if (l != null) l.onSession(current);
    }

    public static boolean running() {
        State s = current.state;
        return s == State.CONNECTING || s == State.LISTENING || s == State.WORKING
                || s == State.WAITING_APPROVAL || s == State.PAUSED;
    }

    /** The only way the state changes. Returns the new snapshot. */
    public static synchronized Snapshot apply(Event e, String detail) {
        State from = current.state;
        State to = next(from, e);
        String line = lineFor(to, e, detail);
        String code = "";
        String reason = "";
        if (to == State.ERROR) {
            reason = detail == null ? "Something went wrong." : detail;
            code = Errors.codeFor(from, e, reason);
        }
        if (to == from && line.equals(current.line)) return current;
        Snapshot s = new Snapshot(to, line, code, reason);
        current = s;
        Journal.line("call: " + from + " -> " + to + (s.line.isEmpty() ? "" : " (" + s.line + ")"));
        Listener l = listener;
        if (l != null) l.onSession(s);
        return s;
    }

    public static Snapshot apply(Event e) {
        return apply(e, null);
    }

    /** A small table, on purpose: every transition is readable in one screen. */
    private static State next(State from, Event e) {
        switch (e) {
            case MISSING_SETUP:
                return State.SETUP;
            case MICROPHONE_ASKED:
                return State.NEEDS_PERMISSION;
            case MICROPHONE_ANSWERED:
                return from == State.NEEDS_PERMISSION ? State.READY : from;
            case START:
                return State.CONNECTING;
            case CONNECTED:
                return State.LISTENING;
            case SPEECH_STARTED:
                return (from == State.LISTENING || from == State.WORKING || from == State.WAITING_APPROVAL)
                        ? State.LISTENING : from;
            case THINKING:
                return (from == State.ENDED || from == State.SETUP || from == State.NEEDS_PERMISSION)
                        ? from : State.WORKING;
            case APPROVAL_NEEDED:
                // A text task asks for a yes too, and it is not "listening" while it does.
                return from == State.ENDED ? from : State.WAITING_APPROVAL;
            case APPROVED:
            case REFUSED:
                return from == State.WAITING_APPROVAL ? State.LISTENING : from;
            case PAUSE:
                return runningOrConnecting(from) ? State.PAUSED : from;
            case RESUME:
                return from == State.PAUSED ? State.LISTENING : from;
            case END:
                return State.ENDED;
            case FAILED:
                return State.ERROR;
            default:
                return from;
        }
    }

    private static boolean runningOrConnecting(State s) {
        return s == State.LISTENING || s == State.WORKING || s == State.WAITING_APPROVAL || s == State.CONNECTING;
    }

    private static String lineFor(State to, Event e, String detail) {
        if (detail != null && !detail.trim().isEmpty()) return detail.trim();
        switch (to) {
            case SETUP: return "Something the call needs is not set up yet.";
            case NEEDS_PERMISSION: return "Waiting for the microphone permission.";
            case READY: return "Ready when you are.";
            case CONNECTING: return "Opening the session.";
            case LISTENING: return e == Event.SPEECH_STARTED ? "Listening to you." : "Listening.";
            case WORKING: return "Working on the phone.";
            case WAITING_APPROVAL: return "Waiting for your yes.";
            case PAUSED: return "Paused. It can still hear the session, but it is not acting.";
            case ENDED: return "Call ended.";
            case ERROR: return "It stopped.";
            default: return "";
        }
    }
}
