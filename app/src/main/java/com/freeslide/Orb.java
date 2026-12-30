package com.freeslide;

/**
 * What the voice orb looks like, from the state the call is really in.
 *
 * One pure mapping: the call's state goes in, the orb's look comes out. Nothing here draws, reads a
 * clock, or knows about a socket, so every state can be checked without a phone, and the view cannot
 * invent a state of its own. A state with nothing behind it looks like an error, not like progress.
 *
 * The levels are the RMS of the audio Live already captures and plays. There is no second recorder:
 * the view is handed a number between 0 and 1 and nothing else.
 *
 * Plain Java, no Android.
 */
public final class Orb {

    /** The shape the orb is in. */
    public enum Shape {
        /** A dim still circle, waiting for the owner to do something. */
        DIM,
        /** A ring turning while the session opens. */
        SPIN,
        /** A ring filling into a solid circle. */
        FILL,
        /** A solid circle breathing with the microphone level. */
        PULSE,
        /** A slow morphing cloud while the model works on the phone. */
        BLOB,
        /** Four vertical bars following the level of the model's voice. */
        PILLS,
        /** A still circle in the warning colour while a yes is waited for. */
        STILL_WARN,
        /** A still grey circle while the call is paused. */
        STILL_DIM,
        /** An outline in the danger colour. */
        OUTLINE_DANGER,
        /** Nothing: the call has ended and the orb is on its way out. */
        GONE
    }

    /** The look for one state. Every field is a fact the view can draw without deciding anything. */
    public static final class Look {
        public final Shape shape;
        /** Which token the fill or outline uses: accent, warn, dim or danger. */
        public final String colour;
        /** How long one full turn takes, 0 when it does not turn. */
        public final long spinPeriodMs;
        /** How far the pulse swings either side of 1.0, 0 when it does not pulse. */
        public final float pulseAmplitude;
        /** True when the orb follows the microphone level. */
        public final boolean followsMicrophone;
        /** True when the orb follows the model's voice level. */
        public final boolean followsOutput;
        /** True when a tap interrupts. */
        public final boolean interruptible;
        /** True when the state carries a button of its own (setup, permission, retry). */
        public final boolean hasAction;
        /** True when the approval card belongs on this screen. */
        public final boolean showsApproval;
        /** True when the caption under the orb is shown. */
        public final boolean showsCaption;

        Look(Shape shape, String colour, long spinPeriodMs, float pulseAmplitude,
             boolean followsMicrophone, boolean followsOutput, boolean interruptible,
             boolean hasAction, boolean showsApproval, boolean showsCaption) {
            this.shape = shape;
            this.colour = colour;
            this.spinPeriodMs = spinPeriodMs;
            this.pulseAmplitude = pulseAmplitude;
            this.followsMicrophone = followsMicrophone;
            this.followsOutput = followsOutput;
            this.interruptible = interruptible;
            this.hasAction = hasAction;
            this.showsApproval = showsApproval;
            this.showsCaption = showsCaption;
        }
    }

    public static final String ACCENT = "accent";
    public static final String WARN = "warn";
    public static final String DIM = "dim";
    public static final String DANGER = "danger";

    /** One full turn of the connecting ring. */
    public static final long SPIN_PERIOD_MS = 1200;

    /** The listening pulse swings between these. */
    public static final float PULSE_MIN = 0.96f;
    public static final float PULSE_MAX = 1.04f;

    private static final Look SETUP = new Look(Shape.DIM, DIM, 0, 0, false, false, false, true, false, true);
    private static final Look NEEDS_PERMISSION =
            new Look(Shape.DIM, DIM, 0, 0, false, false, false, true, false, true);
    private static final Look CONNECTING =
            new Look(Shape.SPIN, ACCENT, SPIN_PERIOD_MS, 0, false, false, false, false, false, true);
    private static final Look READY =
            new Look(Shape.FILL, ACCENT, SPIN_PERIOD_MS, 0, false, false, false, false, false, true);
    private static final Look LISTENING =
            new Look(Shape.PULSE, ACCENT, 0, (PULSE_MAX - PULSE_MIN) / 2f, true, false, false, false, false, true);
    private static final Look WORKING =
            new Look(Shape.BLOB, ACCENT, 0, 0, false, false, false, false, false, true);
    private static final Look WAITING_APPROVAL =
            new Look(Shape.STILL_WARN, WARN, 0, 0, false, false, false, false, true, true);
    private static final Look PAUSED =
            new Look(Shape.STILL_DIM, DIM, 0, 0, false, false, false, false, false, true);
    private static final Look ENDED = new Look(Shape.GONE, DIM, 0, 0, false, false, false, false, false, false);
    private static final Look ERROR =
            new Look(Shape.OUTLINE_DANGER, DANGER, 0, 0, false, false, false, true, false, true);

    private Orb() {
    }

    /**
     * The look for a state, by the name of the call's own state. A null name, or one this app does not
     * know, is an error: it is shown as one rather than as progress, because an unknown state is not a
     * state the call is in. The names are the ones in SessionMachine.State, and test.sh fails if the two
     * lists ever disagree.
     */
    /** Every state the call can be in, by name, in the order the call moves through them. */
    public static final String[] STATES = {
            "SETUP", "NEEDS_PERMISSION", "READY", "CONNECTING", "LISTENING", "WORKING",
            "WAITING_APPROVAL", "PAUSED", "ENDED", "ERROR"};

    public static Look look(String state) {
        String s = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
        switch (s) {
            case "SETUP":
                return SETUP;
            case "NEEDS_PERMISSION":
                return NEEDS_PERMISSION;
            case "CONNECTING":
                return CONNECTING;
            case "READY":
                return READY;
            case "LISTENING":
                return LISTENING;
            case "WORKING":
                return WORKING;
            case "WAITING_APPROVAL":
                return WAITING_APPROVAL;
            case "PAUSED":
                return PAUSED;
            case "ENDED":
                return ENDED;
            case "ERROR":
            default:
                return ERROR;
        }
    }

    /** The look while the model speaks: only when there is a real output level to follow. */
    public static Look speaking(boolean hasOutputSignal) {
        if (!hasOutputSignal) return LISTENING;
        return new Look(Shape.PILLS, ACCENT, 0, 0, false, true, true, false, false, true);
    }

    /** A level between 0 and 1 from the RMS the audio path already has. */
    public static float level(float rms) {
        if (rms <= 0f) return 0f;
        if (rms >= 1f) return 1f;
        return rms;
    }

    /** The scale the pulse draws at, from a level: 0.96 at silence, 1.04 at full. */
    public static float pulseScale(float level) {
        float l = level(level);
        return PULSE_MIN + (PULSE_MAX - PULSE_MIN) * l;
    }

    /** The height of one output bar, 0.15 of the bar at silence and the full bar at full level. */
    public static float barHeight(float level, int index) {
        float l = level(level);
        // Each bar follows the same level with a small offset, so the four read as one shape, not a row.
        float offset = 0.06f * (index % 4);
        return Math.min(1f, 0.15f + l * 0.85f + offset);
    }
}
