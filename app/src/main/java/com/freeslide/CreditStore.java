package com.freeslide;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * Where the credit ledger and its balance live on the phone.
 *
 * Two files under the app's own folder: an append-only ledger, one JSON object per line, and a small
 * snapshot of the balance. The ledger is the truth; the snapshot is what a screen can read without
 * parsing the file. Both are written on every change, the snapshot through a temp file and a rename, so
 * a crash leaves the old file or the new one and never half of each.
 *
 * The reading, the conversion of an older money format and the decision to refuse are all in
 * {@link CreditFiles}, which is plain Java and therefore tested directly. This class only touches the
 * files: it reads them, asks, and writes what it is told to write, keeping a copy of an older file
 * before it is converted.
 *
 * Nothing else in the app writes these files, and nothing in them can be set from a tool.
 */
public final class CreditStore implements Credits.Ledger, Credits.Clock, Durable.Sink {

    private static CreditStore I;
    private static Credits credits;
    private static boolean broken = false;
    /** The application context, set by Prefs.init, which every screen and every service goes through. */
    private static Context APP;
    /** Why the store is not usable, in plain words, for the journal and the settings screen. */
    private static volatile String lastFailure = "";

    /**
     * Give the store a context that does not depend on the session service having run.
     *
     * This is the bug that made a fresh install unusable: the only context the store could see was
     * SessionService.ctx(), which is set in the service's onCreate, so a chat answer or the settings
     * screen - both of which run before any task has ever started - saw no context at all and reported
     * the ledger as unreadable. Prefs.init is called by every entry point, so it is the right place.
     */
    public static synchronized void initApp(Context c) {
        if (c != null) APP = c.getApplicationContext();
    }

    /** The context the store can use, from the service when it is running and from the app otherwise. */
    private static Context context() {
        Context c = SessionService.ctx();
        if (c != null) return c;
        return APP;
    }

    /** Why the store last refused, for the settings screen and the journal. */
    public static String lastFailure() {
        return lastFailure;
    }
    /** True when the balance in hand came from replaying the ledger rather than the snapshot. */
    private boolean rebuiltFromLedger = false;

    private final File dir;
    private final File ledgerFile;
    private final File stateFile;

    private CreditStore(Context c) {
        dir = new File(c.getFilesDir(), "credits");
        ledgerFile = new File(dir, "ledger.jsonl");
        stateFile = new File(dir, "state.json");
    }

    /** Load once, recover anything a crash left open, and keep the one instance. */
    public static synchronized Credits init(Context c) {
        if (credits != null) return credits;
        I = new CreditStore(c);
        I.backupOnUpgrade();
        Credits.State st = I.load();
        if (st == null) {
            // Nothing readable, or a file that could not be converted: refuse rather than start fresh.
            broken = true;
            if (lastFailure.isEmpty()) lastFailure = "the load refused the files in " + I.dir;
            Journal.line("credits: " + lastFailure);
            return null;
        }
        credits = new Credits(st, I, I);
        credits.applySettings(Prefs.creditAllowance(), Prefs.paidEnabled(), Prefs.paidCapCents());
        int recovered = credits.recover(10 * 60 * 1000L);
        if (recovered > 0) {
            Journal.line("credits: " + recovered + " unfinished request(s) settled at their estimate, marked unconfirmed");
        }
        Journal.line("credits: " + credits.describe());
        return credits;
    }

    /**
     * The one balance, or null when there is no trustworthy one.
     *
     * Null means the request must be refused: running on a temporary balance would be spending with
     * no record of it. The only case that starts a fresh balance is a genuine first install, where
     * there is no ledger and no snapshot to read.
     */
    public static synchronized Credits get() {
        if (credits == null) {
            Context c = context();
            if (c == null) {
                lastFailure = "the store has no context yet: neither the session service nor the app has"
                        + " given one, so no file could be read";
                return null;
            }
            return init(c);
        }
        return credits;
    }

    /** True when the store exists but its files could not be read: the ledger refuses everything. */
    public static synchronized boolean broken() {
        return broken;
    }

    @Override
    public long nowMs() {
        return System.currentTimeMillis();
    }

    /**
     * One record, appended and synced, then the snapshot.
     *
     * The answer is whether the record is durably on the disk. When it is not, the caller must not run
     * the request: a reservation nobody can find later is spending with no audit trail. A ledger whose
     * last record was cut off is repaired here, before the new record goes on, so a new transaction is
     * never concatenated onto half of an old one.
     */
    @Override
    public synchronized boolean append(String json) {
        Durable.Done done = Durable.append(this, json);
        if (!done.note.isEmpty()) Journal.line("credits: " + done.note);
        if (!done.written) {
            if (!done.refused) {
                Journal.line("credits: the record was not written, so the request that needed it will not run");
            }
            return false;
        }
        if (credits != null) save(credits.state());
        return true;
    }

    // ------------------------------------------------------------------ the files, for Durable

    @Override
    public String readAll() {
        return read(ledgerFile);
    }

    /** One record at the end of the ledger, flushed and synced. */
    @Override
    public void appendLine(String line) throws Exception {
        if (!dir.exists()) dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(ledgerFile, true)) {
            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        }
    }

    /** The whole ledger, replaced through the temp file and the rename. */
    @Override
    public void replaceAll(String text) throws Exception {
        writeWhole(ledgerFile, text);
    }

    /** The bytes of a ledger that is about to be repaired, kept under a name that is never reused. */
    @Override
    public void backup(String text) throws Exception {
        if (!dir.exists()) dir.mkdirs();
        File keep = new File(dir, "ledger.jsonl.torn-" + System.currentTimeMillis() + ".bak");
        try (FileOutputStream out = new FileOutputStream(keep, false)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        }
    }

    /** The balance, written whole, through a temp file and a rename. */
    private synchronized void save(Credits.State s) {
        try {
            writeWhole(stateFile, CreditFiles.snapshot(s));
        } catch (Throwable t) {
            Journal.line("credits: the balance could not be saved: " + t.getClass().getSimpleName());
        }
    }

    /** One file, written through the temp file and renamed, so a crash leaves one version or the other. */
    private void writeWhole(File target, String body) throws Exception {
        if (!dir.exists()) dir.mkdirs();
        File tmp = new File(dir, target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp, false)) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        }
        if (!tmp.renameTo(target)) {
            // A rename that fails is still better handled by copying than by losing the balance.
            try (RandomAccessFile r = new RandomAccessFile(tmp, "r")) {
                byte[] b = new byte[(int) r.length()];
                r.readFully(b);
                try (FileOutputStream out = new FileOutputStream(target, false)) {
                    out.write(b);
                    out.flush();
                }
            }
            tmp.delete();
        }
    }

    private static String read(File f) {
        try {
            if (!f.exists()) return "";
            try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
                byte[] b = new byte[(int) r.length()];
                r.readFully(b);
                return new String(b, StandardCharsets.UTF_8);
            }
        } catch (Throwable t) {
            Journal.line("credits: " + f.getName() + " could not be read: " + t.getClass().getSimpleName());
            return "";
        }
    }

    /**
     * Read both files and decide what the balance is.
     *
     * A file in the old money format is copied first, then converted in place. If the copy or the
     * conversion fails, nothing is written and no request runs: the original stays where it is.
     */
    private Credits.State load() {
        try {
            boolean ledgerThere = ledgerFile.exists();
            boolean snapshotThere = stateFile.exists();
            CreditFiles.Loaded r = CreditFiles.load(read(stateFile), snapshotThere, read(ledgerFile), ledgerThere);
            if (r.kind == CreditFiles.Kind.REFUSED) {
                lastFailure = r.why + " (files: " + dir + ")";
                Journal.line("credits: " + lastFailure + ", so no request will run");
                return null;
            }
            rebuiltFromLedger = r.kind == CreditFiles.Kind.LEDGER;
            if (r.ledgerOut != null) {
                // The ledger is rewritten only after a conversion or a repair, and always after its
                // previous bytes are kept under a name nothing else uses.
                if (!rewrite(ledgerFile, r.ledgerOut)) {
                    lastFailure = "the ledger could not be rewritten at " + ledgerFile;
                    return null;
                }
            }
            if (r.snapshotOut != null) {
                // The snapshot is derived from the ledger, so it is simply caught up: no copy is owed.
                if (!rewrite(stateFile, r.snapshotOut)) {
                    lastFailure = "the saved balance could not be rewritten at " + stateFile;
                    return null;
                }
            }
            if (!r.why.isEmpty()) Journal.line("credits: " + r.why);
            return r.state;
        } catch (Throwable t) {
            lastFailure = "reading " + dir + " failed with " + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : ": " + t.getMessage());
            Journal.line("credits: " + lastFailure);
            return null;
        }
    }

    /**
     * Keep a copy of whatever was already on the phone before this build reads it.
     *
     * He installed over an earlier version, so the files it left behind are the only record of what it
     * had spent. They are copied once, before anything reads or rewrites them, and a marker file says
     * the copy was made so it is never repeated.
     */
    private void backupOnUpgrade() {
        try {
            if (!dir.exists()) return;
            File marker = new File(dir, "backed-up.txt");
            if (marker.exists()) return;
            boolean any = false;
            for (File f : new File[] {ledgerFile, stateFile}) {
                if (!f.exists() || f.length() == 0) continue;
                File copy = new File(dir, f.getName() + ".before-upgrade.bak");
                if (!copy.exists()) {
                    try (FileOutputStream out = new FileOutputStream(copy, false)) {
                        out.write(read(f).getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        out.getFD().sync();
                    }
                }
                any = true;
            }
            if (any) {
                Journal.line("credits: the files already on this phone were copied to"
                        + " *.before-upgrade.bak before this build read them");
            }
            try (FileOutputStream out = new FileOutputStream(marker, false)) {
                out.write(("copied " + System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
            }
        } catch (Throwable t) {
            Journal.line("credits: the files could not be copied before this build read them: "
                    + t.getClass().getSimpleName());
        }
    }

    /**
     * Keep a copy of the file as it was, then replace it with the converted text.
     *
     * The copy is what makes an interrupted migration recoverable: it is written first and never
     * overwritten, and the new text goes in through a rename, so the file is always one version or the
     * other. A failure at any point leaves the original readable and refuses the request.
     */
    private boolean rewrite(File f, String converted) {
        try {
            if (!dir.exists()) dir.mkdirs();
            File backup = new File(dir, f.getName() + ".before-rewrite-" + System.currentTimeMillis() + ".bak");
            String old = read(f);
            if (!old.isEmpty()) {
                try (FileOutputStream out = new FileOutputStream(backup, false)) {
                    out.write(old.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    out.getFD().sync();
                }
            }
            writeWhole(f, converted);
            Journal.line("credits: " + f.getName() + " was rewritten; the copy before it is " + backup.getName());
            return true;
        } catch (Throwable t) {
            Journal.line("credits: " + f.getName() + " could not be converted ("
                    + t.getClass().getSimpleName() + "), so no request will run");
            return false;
        }
    }

    /** The one line a settings screen can show, even when the ledger cannot be read. */
    public static String describeLine() {
        try {
            Credits c = get();
            if (c == null) {
                String why = lastFailure.isEmpty() ? "the store could not be opened" : lastFailure;
                return "The credit ledger is not readable, so no request will run: " + why;
            }
            return c.describe();
        } catch (Throwable t) {
            return "The credit ledger is not readable, so no request will run: " + t.getClass().getSimpleName();
        }
    }

    /**
     * Put a refused ledger aside and start again, but only when he asks for it.
     *
     * The fail-closed rule stays: nothing here runs on its own, the old files are copied to a name
     * nothing else uses before they are removed, and the fresh balance is the same one a first install
     * gets. It exists so a refused ledger is a state he can get out of, not a phone he cannot use.
     */
    public static synchronized boolean repair() {
        try {
            Context c = context();
            if (c == null) return false;
            File dir = new File(c.getFilesDir(), "credits");
            if (!dir.exists()) dir.mkdirs();
            String stamp = "-" + System.currentTimeMillis() + ".bak";
            for (String name : new String[] {"ledger.jsonl", "state.json"}) {
                File f = new File(dir, name);
                if (!f.exists()) continue;
                File copy = new File(dir, name + ".refused" + stamp);
                try (FileOutputStream out = new FileOutputStream(copy, false)) {
                    out.write(read(f).getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    out.getFD().sync();
                }
                if (!f.delete()) {
                    Journal.line("credits: the refused file " + name + " could not be set aside, so nothing was reset");
                    return false;
                }
                Journal.line("credits: the refused file " + name + " was kept as " + copy.getName());
            }
            credits = null;
            broken = false;
            lastFailure = "";
            Journal.line("credits: the refused ledger was set aside and a fresh balance will be started");
            return get() != null;
        } catch (Throwable t) {
            Journal.line("credits: the repair failed: " + t.getClass().getSimpleName());
            return false;
        }
    }

    /** Everything he needs to copy out when the ledger refuses, in one block. */
    public static String diagnose() {
        StringBuilder sb = new StringBuilder();
        Context c = context();
        if (c == null) {
            sb.append("context: none yet (no screen and no service has given one)\n");
        } else {
            java.io.File files = c.getFilesDir();
            sb.append("files dir: ").append(files == null ? "null" : files.getAbsolutePath()).append('\n');
        }
        if (I == null) {
            sb.append("store: not created yet\n");
        } else {
            sb.append("credits dir: ").append(I.dir.getAbsolutePath())
                    .append(I.dir.exists() ? " (exists)" : " (missing)").append('\n');
            sb.append("ledger: ").append(describeFile(I.ledgerFile)).append('\n');
            sb.append("balance: ").append(describeFile(I.stateFile)).append('\n');
        }
        sb.append("state: ").append(broken ? "refused" : "ok").append('\n');
        sb.append("reason: ").append(lastFailure.isEmpty() ? "none recorded" : lastFailure).append('\n');
        sb.append("version: ").append(Build.VERSION.RELEASE).append(" sdk ").append(Build.VERSION.SDK_INT);
        return sb.toString();
    }

    /** One file, with the three facts that decide whether it can be read. */
    private static String describeFile(File f) {
        StringBuilder sb = new StringBuilder(f.getName());
        sb.append(f.exists() ? " exists" : " missing");
        if (f.exists()) sb.append(", ").append(f.length()).append(" bytes");
        String text = f.exists() ? read(f) : "";
        if (!text.isEmpty()) {
            sb.append(", ").append(text.contains("\"v\":" + Snapshot.FORMAT) ? "format " + Snapshot.FORMAT
                    : (text.contains("#end") ? "format 1" : "unmarked"));
            int nl = text.indexOf('\n');
            String first = nl < 0 ? text : text.substring(0, nl);
            sb.append(", first line ").append(first.length() > 90 ? first.substring(0, 90) + "..." : first);
        }
        return sb.toString();
    }

    /** The last few ledger lines, for the diagnostics screen. */
    public static String recentLines(int max) {
        try {
            if (I == null || !I.ledgerFile.exists()) return "";
            StringBuilder sb = new StringBuilder();
            try (RandomAccessFile r = new RandomAccessFile(I.ledgerFile, "r")) {
                long len = r.length();
                int take = (int) Math.min(len, 8000);
                byte[] b = new byte[take];
                r.seek(len - take);
                r.readFully(b);
                String all = new String(b, StandardCharsets.UTF_8);
                String[] lines = all.split("\n");
                int from = Math.max(0, lines.length - max);
                for (int i = from; i < lines.length; i++) sb.append(lines[i]).append('\n');
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
