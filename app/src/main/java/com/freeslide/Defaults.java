package com.freeslide;

/**
 * The model ids the app ships with, in one place and free of Android, so a test can check every one of
 * them against the price list instead of trusting that they are all still free.
 */
public final class Defaults {

    /** The model a task step uses first. */
    public static final String MODEL = "gemini-3.5-flash-lite";

    /** The model a plain answer uses, which is the stronger one. */
    public static final String ANSWER_MODEL = "gemini-3.8-flash";

    /** The chain, cheapest first. */
    public static final String[] CHAIN = {
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.6-flash",
            "gemini-helium",
            "gemini-4-hydrogen"
    };

    private Defaults() {
    }
}
