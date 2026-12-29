package com.freeslide;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the credit ledger and its balance live on the phone.
 *
 * Two files under the app's own folder: an append-only ledger, one JSON object per line, and a small
 * snapshot of the balance. The ledger is the truth; the snapshot is what a screen can read without
 * parsing the file. Both are written on every change, the snapshot through a temp file and a rename, so
 * a crash leaves the old file or the new one and never half of each.
 *
 * Nothing else in the app writes these files, and nothing in them can be set from a tool.
 */
public final class CreditStore implements Credits.Ledger, Credits.Clock {

    private static CreditStore I;
    private static Credits credits;
    private static boolean broken = false;
    /** True when the balance in hand came from replaying the ledger rather than the snapshot. */
    private boolean rebuiltFromLedger = false;

    private final File dir;
    private final File ledgerFile;
    private final File stateFile;
    private final File tempFile;

    private CreditStore(Context c) {
        dir = new File(c.getFilesDir(), "credits");
        ledgerFile = new File(dir, "ledger.jsonl");
        stateFile = new File(dir, "state.json");
        tempFile = new File(dir, "state.json.tmp");
    }

    /** Load once, recover anything a crash left open, and keep the one instance. */
    public static synchronized Credits init(Context c) {
        if (credits != null) return credits;
        I = new CreditStore(c);
        boolean ledgerThere = I.ledgerFile.exists();
        boolean snapshotThere = I.stateFile.exists();
        Credits.State st = I.load();
        if (!CreditGate.canRun(true, ledgerThere, snapshotThere, st != null, st != null && !I.rebuiltFromLedger)) {
            // Nothing readable and files that should have been: refuse rather than start fresh.
            broken = true;
            Journal.line("credits: the ledger and the snapshot could not be read, so no request will run");
            return null;
        }
        if (st == null) {
            // The files are there and neither the snapshot nor the ledger could be read. There is no
            // honest balance to run on, so there is no balance at all until the files are readable.
            broken = true;
            Journal.line("credits: the ledger and the snapshot could not be read, so no request will run");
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

    /** One line, appended, then the snapshot. Never a rewrite of an earlier line. */
    @Override
    public synchronized void append(String json) {
        try {
            if (!dir.exists()) dir.mkdirs();
            try (FileOutputStream out = new FileOutputStream(ledgerFile, true)) {
                out.write((json + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
        } catch (Throwable t) {
            Journal.line("credits: the ledger could not be written: " + t.getClass().getSimpleName());
        }
        if (credits != null) save(credits.state());
    }

    /** The balance, written whole, through a temp file and a rename. */
    private synchronized void save(Credits.State s) {
        try {
            if (!dir.exists()) dir.mkdirs();
            JSONObject o = new JSONObject();
            o.put("day", s.dayKey);
            o.put("spent", s.spentToday);
            o.put("reserved", s.reservedToday);
            o.put("month", s.monthKey);
            o.put("paid", s.paidCents);
            o.put("paidReserved", s.paidReservedCents);
            o.put("seen", s.lastSeenMs);
            o.put("allowance", s.allowance);
            o.put("paidOn", s.paidEnabled);
            o.put("cap", s.capCents);
            // Requests that were running when the app stopped: without these a killed request would be
            // forgotten instead of settled at its estimate.
            org.json.JSONArray held = new org.json.JSONArray();
            if (s.held != null) for (String h : s.held) held.put(h);
            o.put("held", held);
            org.json.JSONArray pend = new org.json.JSONArray();
            if (s.pending != null) for (String h : s.pending) pend.put(h);
            o.put("pending", pend);
            // The last line is a sentinel. A file that does not end with it was cut off mid-write and
            // is not trusted: the balance is rebuilt from the ledger instead.
            String body = o.toString() + "\n#end\n";
            try (FileOutputStream out = new FileOutputStream(tempFile, false)) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
            }
            if (!tempFile.renameTo(stateFile)) {
                // A rename that fails is still better handled by copying than by losing the balance.
                try (RandomAccessFile r = new RandomAccessFile(tempFile, "r")) {
                    byte[] b = new byte[(int) r.length()];
                    r.readFully(b);
                    try (FileOutputStream out = new FileOutputStream(stateFile, false)) {
                        out.write(b);
                        out.flush();
                    }
                }
                tempFile.delete();
            }
        } catch (Throwable t) {
            Journal.line("credits: the balance could not be saved: " + t.getClass().getSimpleName());
        }
    }

    private Credits.State load() {
        Credits.State s = new Credits.State();
        try {
            if (!stateFile.exists()) {
                Credits.State rebuilt = rebuildFromLedger("there was no snapshot");
                if (rebuilt != null) return rebuilt;
                // No snapshot and no usable ledger: a genuine first install if there is no ledger file
                // at all, and unreadable if there is one.
                return ledgerFile.exists() ? null : s;
            }
            StringBuilder sb = new StringBuilder();
            try (RandomAccessFile r = new RandomAccessFile(stateFile, "r")) {
                byte[] b = new byte[(int) r.length()];
                r.readFully(b);
                sb.append(new String(b, StandardCharsets.UTF_8));
            }
            String all = sb.toString();
            if (!all.endsWith("#end\n")) {
                Credits.State rebuilt = rebuildFromLedger("the snapshot was cut off mid-write");
                if (rebuilt != null) return rebuilt;
            }
            int cut = all.lastIndexOf('}');
            if (cut < 0) {
                Credits.State rebuilt = rebuildFromLedger("the snapshot had no object in it");
                return rebuilt == null ? s : rebuilt;
            }
            JSONObject o = new JSONObject(all.substring(0, cut + 1));
            s.dayKey = o.optString("day", "");
            s.spentToday = o.optInt("spent", 0);
            s.reservedToday = o.optInt("reserved", 0);
            s.monthKey = o.optString("month", "");
            s.paidCents = o.optInt("paid", 0);
            s.paidReservedCents = o.optInt("paidReserved", 0);
            s.lastSeenMs = o.optLong("seen", 0);
            s.allowance = o.optInt("allowance", 1000);
            s.paidEnabled = o.optBoolean("paidOn", false);
            s.capCents = o.optInt("cap", 500);
            s.pending = new ArrayList<>();
            org.json.JSONArray pend = o.optJSONArray("pending");
            if (pend != null) {
                for (int i = 0; i < pend.length(); i++) {
                    String h = pend.optString(i, "");
                    if (!h.isEmpty()) s.pending.add(h);
                }
            }
            s.held = new ArrayList<>();
            org.json.JSONArray held = o.optJSONArray("held");
            if (held != null) {
                for (int i = 0; i < held.length(); i++) {
                    String h = held.optString(i, "");
                    if (!h.isEmpty()) s.held.add(h);
                }
            }
        } catch (Throwable t) {
            Credits.State rebuilt = rebuildFromLedger("the snapshot could not be read ("
                    + t.getClass().getSimpleName() + ")");
            if (rebuilt != null) return rebuilt;
            Journal.line("credits: neither the snapshot nor the ledger could be read");
            return null;
        }
        return s;
    }

    /**
     * The balance, recomputed from the append-only ledger.
     *
     * This is the only way a lost or torn snapshot is handled: never a guess, never a fresh allowance,
     * and never a second copy of a transaction, because the replay takes each line once.
     */
    private Credits.State rebuildFromLedger(String why) {
        try {
            if (!ledgerFile.exists()) return null;
            List<String> lines = new ArrayList<>();
            try (RandomAccessFile r = new RandomAccessFile(ledgerFile, "r")) {
                byte[] b = new byte[(int) r.length()];
                r.readFully(b);
                for (String l : new String(b, StandardCharsets.UTF_8).split("\n")) {
                    if (!l.trim().isEmpty()) lines.add(l);
                }
            }
            if (lines.isEmpty()) return null;
            Credits.State st = Credits.replay(lines);
            rebuiltFromLedger = true;
            st.allowance = Prefs.creditAllowance();
            st.paidEnabled = Prefs.paidEnabled();
            st.capCents = Prefs.paidCapCents();
            Journal.line("credits: " + why + ", so the balance was rebuilt from " + lines.size()
                    + " ledger line(s): " + st.spentToday + " spent today");
            return st;
        } catch (Throwable t) {
            Journal.line("credits: the ledger could not be replayed: " + t.getClass().getSimpleName());
            return null;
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
