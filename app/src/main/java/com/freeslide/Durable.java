package com.freeslide;

/**
 * One durable append, and what happens when the disk says no.
 *
 * A record that is only in a buffer is not a record. The append this class performs is written and
 * synced before it returns true, and when it returns false nothing may run: a request whose ledger
 * record did not reach the disk is spending with no audit trail, which is the one thing the ledger
 * exists to prevent.
 *
 * The final record is inspected before the new one goes on. A complete ledger gets a plain append; a
 * ledger whose last record is incomplete is copied to a backup and repaired first, so a new transaction
 * is never concatenated onto half of an old one. Corruption anywhere else refuses the append.
 *
 * Plain Java over a small sink, so both failure cases - the write failing and the sync failing - are
 * injected and tested.
 */
public final class Durable {

    /** The file operations, as the store on the phone performs them. */
    public interface Sink {
        /** The whole ledger as it is on disk now. */
        String readAll() throws Exception;

        /** Add one record at the end, and sync it. */
        void appendLine(String line) throws Exception;

        /** Replace the whole ledger, atomically, and sync it. */
        void replaceAll(String text) throws Exception;

        /** Keep the bytes of a ledger that is about to be repaired. */
        void backup(String text) throws Exception;
    }

    /** What happened, in a shape the caller can act on. */
    public static final class Done {
        /** True only when the record is durably on the disk. */
        public final boolean written;
        /** True when the ledger cannot be reconciled, so nothing may run. */
        public final boolean refused;
        /** A plain reason for the journal, empty when there is nothing to say. */
        public final String note;

        Done(boolean written, boolean refused, String note) {
            this.written = written;
            this.refused = refused;
            this.note = note == null ? "" : note;
        }
    }

    private Durable() {
    }

    /** Append one record, repairing a torn tail first. */
    public static Done append(Sink sink, String line) {
        return append(sink, line, System.currentTimeMillis());
    }

    public static Done append(Sink sink, String line, long nowMs) {
        if (line == null || line.trim().isEmpty()) {
            return new Done(false, true, "an empty record was not written");
        }
        try {
            String led = sink.readAll();
            CreditFiles.Append plan = CreditFiles.beforeAppend(led, line, nowMs);
            if (plan.refuse) {
                return new Done(false, true, plan.note);
            }
            if (plan.text == null) {
                sink.appendLine(line);
                return new Done(true, false, plan.note);
            }
            // The bytes as they were are kept first: if anything after this fails, the fragment is
            // still readable by a person, even though the app refused to run on it.
            sink.backup(led);
            sink.replaceAll(plan.text);
            return new Done(true, false, plan.note);
        } catch (Throwable t) {
            return new Done(false, false, "the ledger could not be written ("
                    + t.getClass().getSimpleName() + "), so no request will run");
        }
    }
}
