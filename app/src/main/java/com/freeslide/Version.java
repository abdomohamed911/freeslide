package com.freeslide;

/**
 * The one place the version lives.
 *
 * It used to live in build.sh alone, which is how the app could be built as 1.41.3 while the committed
 * build.sh still said 1.41.2. Now build.sh reads these two values, so the manifest, the file name and the
 * app cannot disagree, and test.sh fails if they ever do.
 */
public final class Version {

    public static final String NAME = "1.44.69";
    public static final int CODE = 136;

    private Version() {
    }

    /** What the settings screen and an error report say. */
    public static String line() {
        return NAME + " (" + CODE + ")";
    }
}
