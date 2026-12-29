package com.freeslide;

/**
 * The small note a run leaves behind so a restart can pick it up without guessing.
 *
 * What it holds: the goal, the plan, the last action that was confirmed to have run, and the action that
 * was in flight when the run stopped. What it never holds: a screenshot, screen text, or anything the
 * model said. It is a few hundred characters, and it is meant to be readable in the journal.
 *
 * The rule that matters is the last field. An action that was in flight when the process died has an
 * unknown result: it may have sent the message or it may not have. Repeating it blindly is how the same
 * message gets sent twice, so the checkpoint remembers the safety group of that action and the app asks
 * before doing it again. A factory reset or a payment in flight is refused again, as always.
 *
 * This class is plain Java: the format, the rules and the staleness are tested without a phone.
 * {@link CheckpointStore} is the part that touches the file.
 */
public final class Checkpoint {

    /** The format this version writes. An older or unknown one is ignored rather than guessed at. */
    public static final int VERSION = 1;

    /** A checkpoint older than this is not picked up: it is a note about a different day. */
    public static final long MAX_AGE_MS = 12 * 60 * 60 * 1000L;

    public static final class Saved {
        public final int version;
        public final String chatId;
        public final String goal;
        public final String plan;
        public final String lastConfirmed;
        public final String pending;
        /** The safety group of the pending action: FREE, ASK or NEVER. */
        public final String pendingGroup;
        public final int step;
        public final long savedAtMs;

        Saved(int version, String chatId, String goal, String plan, String lastConfirmed, String pending,
              String pendingGroup, int step, long savedAtMs) {
            this.version = version;
            this.chatId = nz(chatId);
            this.goal = nz(goal);
            this.plan = nz(plan);
            this.lastConfirmed = nz(lastConfirmed);
            this.pending = nz(pending);
            this.pendingGroup = nz(pendingGroup);
            this.step = step;
            this.savedAtMs = savedAtMs;
        }

        /** True when an action was in flight and its result is unknown. */
        public boolean hasPending() {
            return !pending.trim().isEmpty();
        }

        /**
         * True when the action that was in flight was not free, so running it again without asking could
         * send something twice or delete the wrong thing.
         */
        public boolean unknownRisky() {
            if (!hasPending()) return false;
            return !"FREE".equalsIgnoreCase(pendingGroup);
        }

        public boolean stale(long nowMs) {
            if (savedAtMs <= 0) return true;
            long age = nowMs - savedAtMs;
            return age < 0 || age > MAX_AGE_MS;
        }

        /** One short block for the journal and for the model, with no screen text in it. */
        public String summary() {
            StringBuilder sb = new StringBuilder();
            sb.append("goal: ").append(goal);
            if (!plan.isEmpty()) sb.append("\nplan: ").append(plan);
            if (!lastConfirmed.isEmpty()) sb.append("\nthe last action that was confirmed: ").append(lastConfirmed);
            if (hasPending()) {
                sb.append("\nthis was in flight when the run stopped: ").append(pending)
                        .append(" (").append(pendingGroup.isEmpty() ? "unknown" : pendingGroup).append(")");
            }
            sb.append("\nstep ").append(step);
            return sb.toString();
        }
    }

    private Checkpoint() {
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    /** One field per line, with the two characters that would break the format escaped. */
    private static String esc(String s) {
        String t = nz(s);
        StringBuilder sb = new StringBuilder(t.length() + 8);
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\\') sb.append("\\\\");
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else sb.append(c);
        }
        return sb.toString();
    }

    private static String unesc(String s) {
        String t = nz(s);
        StringBuilder sb = new StringBuilder(t.length());
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\\' && i + 1 < t.length()) {
                char n = t.charAt(++i);
                if (n == 'n') sb.append('\n');
                else if (n == 'r') sb.append('\r');
                else sb.append(n);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** The text to write. Never a screenshot, never screen text, never anything the model said. */
    public static String encode(String chatId, String goal, String plan, String lastConfirmed,
                                String pending, String pendingGroup, int step, long nowMs) {
        StringBuilder sb = new StringBuilder();
        sb.append("version=").append(VERSION).append('\n');
        sb.append("saved=").append(nowMs).append('\n');
        sb.append("chat=").append(esc(chatId)).append('\n');
        sb.append("goal=").append(esc(goal)).append('\n');
        sb.append("plan=").append(esc(plan)).append('\n');
        sb.append("last=").append(esc(lastConfirmed)).append('\n');
        sb.append("pending=").append(esc(pending)).append('\n');
        sb.append("pendingGroup=").append(esc(pendingGroup)).append('\n');
        sb.append("step=").append(step).append('\n');
        return sb.toString();
    }

    /** The note, or null when it is empty, unreadable, or from a format this build does not know. */
    public static Saved decode(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        String[] lines = text.split("\n", -1);
        int version = -1;
        long saved = 0;
        String chat = "", goal = "", plan = "", last = "", pending = "", group = "";
        int step = 0;
        for (String line : lines) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq);
            String value = line.substring(eq + 1);
            switch (key) {
                case "version": version = whole(value); break;
                case "saved": saved = wholeLong(value); break;
                case "chat": chat = unesc(value); break;
                case "goal": goal = unesc(value); break;
                case "plan": plan = unesc(value); break;
                case "last": last = unesc(value); break;
                case "pending": pending = unesc(value); break;
                case "pendingGroup": group = unesc(value); break;
                case "step": step = whole(value); break;
                default: break;
            }
        }
        if (version != VERSION) return null;
        if (goal.trim().isEmpty() && chat.trim().isEmpty()) return null;
        return new Saved(version, chat, goal, plan, last, pending, group, step, saved);
    }

    private static int whole(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return -1;
        }
    }

    private static long wholeLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable t) {
            return 0;
        }
    }
}
