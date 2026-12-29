package com.freeslide;

import android.content.Context;

import org.json.JSONObject;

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
 * Nothing else in the app writes these files, and nothing in them can be set from a tool.
 */
public final class CreditStore implements Credits.Ledger, Credits.Clock {

    private static CreditStore I;
    private static Credits credits;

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
        Credits.State st = I.load();
        credits = new Credits(st, I, I);
        credits.applySettings(Prefs.creditAllowance(), Prefs.paidEnabled(), Prefs.paidCapCents());
        int recovered = credits.recover(10 * 60 * 1000L);
        if (recovered > 0) {
            Journal.line("credits: " + recovered + " unfinished request(s) settled at their estimate, marked unconfirmed");
        }
        Journal.line("credits: " + credits.describe());
        return credits;
    }

    /** The one balance. Safe to call before init: it loads itself. */
    public static synchronized Credits get() {
        if (credits == null) {
            Context c = SessionService.ctx();
            if (c == null) {
                // No context yet: a balance with no file behind it, so nothing is ever blocked by a
                // missing store. The moment the app has a context, the real store takes over.
                return new Credits(new Credits.State(), System::currentTimeMillis, json -> {
                });
            }
            return init(c);
        }
        return credits;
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
            try (FileOutputStream out = new FileOutputStream(tempFile, false)) {
                out.write(o.toString().getBytes(StandardCharsets.UTF_8));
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
            if (!stateFile.exists()) return s;
            StringBuilder sb = new StringBuilder();
            try (RandomAccessFile r = new RandomAccessFile(stateFile, "r")) {
                byte[] b = new byte[(int) r.length()];
                r.readFully(b);
                sb.append(new String(b, StandardCharsets.UTF_8));
            }
            JSONObject o = new JSONObject(sb.toString());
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
        } catch (Throwable t) {
            Journal.line("credits: the balance could not be read, starting a fresh one: " + t.getClass().getSimpleName());
        }
        return s;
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
