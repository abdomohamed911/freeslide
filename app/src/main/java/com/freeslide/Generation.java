package com.freeslide;

/**
 * Which reading of the screen an element number belongs to.
 *
 * Element numbers are only true for the screen they were read from. If the screen changes after the
 * model was given the list, pressing "element 5" presses whatever is at number five now, which can be a
 * different control entirely. The app counts every reading of the screen, hands the number out with the
 * list, and refuses a press that carries an older one.
 */
public final class Generation {

    private long now = 0;

    /** A new reading of the screen. */
    public synchronized long next() {
        now++;
        return now;
    }

    public synchronized long current() {
        return now;
    }

    /** True when the number the model used is not the current reading. */
    public synchronized boolean stale(long given) {
        return given != now;
    }

    /** True when the caller did not say which reading it meant: that is stale too, and said so plainly. */
    public synchronized boolean missing(long given) {
        return given <= 0;
    }
}
