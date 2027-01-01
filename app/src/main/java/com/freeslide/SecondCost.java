package com.freeslide;

/**
 * What the second opinion reserves before it runs.
 *
 * It used to be {@code Math.max(1L, price)}, so a free model, priced at zero, was asked for as if it cost a
 * micro-dollar. The ledger refused the reservation and every run carried on without its check, saying "no credits
 * for the second opinion" on a fresh balance: the verification switched itself off for a reason that was not true.
 *
 * Plain Java, no Android: the arithmetic is the whole thing, and it is what the test pins.
 */
public final class SecondCost {

    private SecondCost() {
    }

    /**
     * The money to reserve: the price itself. A free model reserves nothing, and a negative price means the build
     * does not know what it costs, which is a refusal rather than a guess.
     */
    public static long microUsd(long priced) {
        return priced < 0 ? -1 : priced;
    }
}
