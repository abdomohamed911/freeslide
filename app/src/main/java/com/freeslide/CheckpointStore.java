package com.freeslide;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * The checkpoint on disk: one small file, written through a temporary file and a rename so a crash
 * leaves the old note or the new one and never half of each.
 *
 * A note that cannot be read is deleted rather than trusted: a checkpoint is a convenience for the next
 * run, and a damaged one must not become a story about what happened.
 */
public final class CheckpointStore {

    private static volatile Context APP;

    public static void initApp(Context c) {
        if (c != null) APP = c.getApplicationContext();
    }

    private static File file() {
        Context c = APP;
        if (c == null) c = SessionService.ctx();
        if (c == null) return null;
        return new File(c.getFilesDir(), "checkpoint.txt");
    }

    /** The note from the last run, or null when there is none or it cannot be read. */
    public static Checkpoint.Saved read() {
        try {
            File f = file();
            if (f == null || !f.exists()) return null;
            RandomAccessFile in = new RandomAccessFile(f, "r");
            byte[] buf;
            try {
                long len = in.length();
                if (len <= 0 || len > 64 * 1024) return null;
                buf = new byte[(int) len];
                in.readFully(buf);
            } finally {
                in.close();
            }
            Checkpoint.Saved saved = Checkpoint.decode(new String(buf, StandardCharsets.UTF_8));
            if (saved == null) {
                Journal.line("checkpoint: the note on disk could not be read, so it was removed");
                clear();
            }
            return saved;
        } catch (Throwable t) {
            Journal.line("checkpoint: reading it failed with " + Crash.firstLine(t));
            return null;
        }
    }

    /** Write the note, replacing the old one in one step. */
    public static boolean write(Checkpoint.Saved saved) {
        if (saved == null) return false;
        try {
            File f = file();
            if (f == null) return false;
            String text = Checkpoint.encode(saved.chatId, saved.goal, saved.plan, saved.lastConfirmed,
                    saved.pending, saved.pendingGroup, saved.step, saved.savedAtMs);
            File tmp = new File(f.getParentFile(), "checkpoint.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(text.getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
            } finally {
                out.close();
            }
            return tmp.renameTo(f);
        } catch (Throwable t) {
            Journal.line("checkpoint: writing it failed with " + Crash.firstLine(t));
            return false;
        }
    }

    /** Forget the note: the task ended, one way or the other. */
    public static void clear() {
        try {
            File f = file();
            if (f != null && f.exists() && !f.delete()) {
                Journal.line("checkpoint: the note at " + f + " could not be removed");
            }
            File tmp = f == null ? null : new File(f.getParentFile(), "checkpoint.tmp");
            if (tmp != null && tmp.exists()) tmp.delete();
        } catch (Throwable ignored) {
        }
    }
}
