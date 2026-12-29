package com.freeslide;

/**
 * One start at a time.
 *
 * The voice session had two ways in and no guard between them: the app's Live button and the call
 * screen both start one, and each did it on its own thread. Two threads ran the start together, two
 * sockets opened, two setup messages went out on the same session, and the server closed it with
 * "Setup message must only be sent once, as the first message." The owner saw voice that never
 * started and a bar that said voice off.
 *
 * This is the guard, kept as plain Java so it can be tested with javac and java and no phone.
 */
public final class Once {

    private boolean running;
    private int refused;

    /** True if the caller may go ahead; false when something is already in flight. */
    synchronized boolean begin() {
        if (running) {
            refused++;
            return false;
        }
        running = true;
        return true;
    }

    synchronized void end() {
        running = false;
    }

    synchronized boolean running() {
        return running;
    }

    /** How many times a second start was turned away: what a double tap looks like from here. */
    synchronized int refused() {
        return refused;
    }
}
