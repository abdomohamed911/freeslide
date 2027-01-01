package com.freeslide;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The log as a file, so a device report can be the whole log instead of one screenful.
 *
 * On the test phone the Logs screen shows a window of the log and the copy button puts the rest on a clipboard
 * nothing can read back, so every report was limited to what fitted on the screen. That is not a QA inconvenience:
 * a long run cannot be verified at all, and a fix cannot be proven from a truncated log.
 *
 * The file goes to Download/Freeslide on the phone, where a file manager or an adb pull can reach it, and it holds
 * every line still kept, not the part that happens to be on screen.
 */
public final class LogExport {

    private LogExport() {
    }

    /** The folder, under Download, that the exports land in. */
    public static final String FOLDER = "Download/Freeslide";

    /** The file name, with the moment it was taken so two exports cannot overwrite each other. */
    public static String name(long at) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US);
        return "freeslide-log-" + f.format(new Date(at)) + ".txt";
    }

    /** The body: a header naming the build, then every line, in order. */
    public static String body(String version, long at, List<String> lines) {
        StringBuilder sb = new StringBuilder();
        sb.append("Freeslide ").append(version == null ? "" : version).append(" log, exported ")
                .append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(at)))
                .append('\n');
        int n = 0;
        if (lines != null) {
            for (String s : lines) {
                if (s == null) continue;
                sb.append(s).append('\n');
                n++;
            }
        }
        sb.append("-- ").append(n).append(" line(s) --\n");
        return sb.toString();
    }
}
