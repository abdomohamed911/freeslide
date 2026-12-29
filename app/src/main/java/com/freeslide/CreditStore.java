package com.freeslide;

import android.content.Context;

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
        Credits.State st = I.load();
        if (st == null) {
            // Nothing readable, or a file that could not be converted: refuse rather than start fresh.
            broken = true;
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
            Context c = SessionService.ctx();
            if (c == null) return null;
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
                Journal.line("credits: " + r.why + ", so no request will run");
                return null;
            }
            rebuiltFromLedger = r.kind == CreditFiles.Kind.LEDGER;
            if (r.ledgerOut != null) {
                // The ledger is rewritten only after a conversion or a repair, and always after its
                // previous bytes are kept under a name nothing else uses.
                if (!rewrite(ledgerFile, r.ledgerOut)) return null;
            }
            if (r.snapshotOut != null) {
                // The snapshot is derived from the ledger, so it is simply caught up: no copy is owed.
                if (!rewrite(stateFile, r.snapshotOut)) return null;
            }
            if (!r.why.isEmpty()) Journal.line("credits: " + r.why);
            return r.state;
        } catch (Throwable t) {
            Journal.line("credits: the balance could not be read: " + t.getClass().getSimpleName());
            return null;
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
            if (c == null) return "The credit ledger is not readable, so no request will run";
            return c.describe();
        } catch (Throwable t) {
            return "The credit ledger is not readable, so no request will run";
        }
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
