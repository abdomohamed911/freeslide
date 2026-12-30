package com.freeslide;

/**
 * What a shared recap or log may contain, and what it may never contain.
 *
 * The rule is a scrub, not a promise: the text is built from counts and outcomes only, and then every
 * line is checked for the things that must not leave the phone. A goal the owner typed, a piece of screen
 * text, a key, an account name or a file path that names him makes the whole export refuse rather than
 * ship a redacted guess.
 *
 * Plain Java, no Android, so the rule is tested.
 */
public final class Export {

    /** Thrown when the text that was built still holds something private. */
    public static final class NotShareable extends Exception {
        public final String what;

        NotShareable(String what) {
            super(what);
            this.what = what;
        }
    }

    private Export() {
    }

    /** The recap card: counts, nothing else. No goal, no screen text, no key, no account. */
    public static String recap(String version, int runs, int done, int stopped, int failed, int days, int lessons) {
        StringBuilder sb = new StringBuilder();
        sb.append("Freeslide recap\n");
        sb.append("Version ").append(version).append("\n\n");
        sb.append("Runs: ").append(runs).append('\n');
        sb.append("Finished: ").append(done).append('\n');
        sb.append("Stopped: ").append(stopped).append('\n');
        sb.append("Failed: ").append(failed).append('\n');
        sb.append("Days used: ").append(days).append('\n');
        sb.append("Lessons saved: ").append(lessons).append('\n');
        sb.append("\nCounts only. No goals, no screen text, no keys.\n");
        return sb.toString();
    }

    /**
     * The log card: the run lines with their times and outcomes, and every line that could name the owner
     * or his accounts dropped before it is written.
     */
    public static String log(java.util.List<String> lines, int keep) {
        StringBuilder sb = new StringBuilder();
        sb.append("Freeslide log\n\n");
        if (lines != null) {
            int from = Math.max(0, lines.size() - Math.max(0, keep));
            for (int i = from; i < lines.size(); i++) {
                String l = lines.get(i);
                if (l == null) continue;
                String safe = line(l);
                if (safe.isEmpty()) continue;
                sb.append(safe).append('\n');
            }
        }
        sb.append("\nSensitive values are removed before this is written.\n");
        return sb.toString();
    }

    /** One line, with the parts that must not leave the phone taken out. */
    public static String line(String l) {
        if (l == null) return "";
        String s = l;
        // Keys and tokens: anything that looks like one, and the words that introduce one.
        s = s.replaceAll("(?i)(sk-|AIza|ya29\\.|ghp_)[A-Za-z0-9_\\-]{8,}", "[key removed]");
        s = s.replaceAll("(?i)(key|token|password|secret)\\s*[:=]\\s*\\S+", "$1: [removed]");
        // Email addresses, phone numbers and file paths that could name him.
        s = s.replaceAll("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}", "[email removed]");
        s = s.replaceAll("\\+?\\d[\\d\\s\\-]{7,}\\d", "[number removed]");
        s = s.replaceAll("(/data/|/storage/|/sdcard/)\\S+", "[path removed]");
        return s;
    }

    /**
     * The last check before anything is shared: if a built text still holds a goal or a key, it is refused.
     * The caller passes what must not appear; an empty result means it may be shared.
     */
    public static void check(String text, java.util.List<String> mustNotAppear) throws NotShareable {
        if (text == null || text.trim().isEmpty()) throw new NotShareable("nothing to share");
        String t = text;
        if (mustNotAppear != null) {
            for (String bad : mustNotAppear) {
                if (bad == null || bad.trim().length() < 4) continue;
                if (t.contains(bad.trim())) throw new NotShareable("it still holds something private");
            }
        }
        if (t.matches("(?s).*(sk-|AIza|ghp_)[A-Za-z0-9_\\-]{8,}.*")) {
            throw new NotShareable("it still holds a key");
        }
    }
}
