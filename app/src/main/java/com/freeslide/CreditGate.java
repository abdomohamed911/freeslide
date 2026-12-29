package com.freeslide;

/**
 * Whether the app may run a request at all, given what it could read.
 *
 * The rule is fail closed: no trustworthy balance means no request. The one exception is a genuine
 * first install, where there is no ledger and no snapshot yet, because a fresh install has nothing to
 * protect and must still work.
 *
 * Plain Java, so both cases are tested rather than asserted.
 */
public final class CreditGate {

    public static boolean canRun(boolean hasContext, boolean ledgerFileExists, boolean snapshotFileExists,
                                 boolean snapshotReadable, boolean ledgerReadable) {
        if (!hasContext) return false;
        if (!ledgerFileExists && !snapshotFileExists) return true;   // a genuine first install
        return snapshotReadable || ledgerReadable;
    }

    private CreditGate() {
    }
}
