package com.freeslide;

/**
 * Writing the export where a phone can hand it over.
 *
 * Kept out of LogExport so the naming and the body can be tested without Android. This half is the only part that
 * touches the system: the app's own file in the shared Downloads collection, so no permission is asked for.
 */
public final class LogFile {

    private LogFile() {
    }

    /**
     * Writes the log to Download/Freeslide and returns the path as the phone shows it, or "" when it could not
     * be written. No permission is asked for: this is the app's own file in the shared Downloads collection.
     */
    public static String save(android.content.Context c) {
        if (c == null) return "";
        long now = System.currentTimeMillis();
        String name = LogExport.name(now);
        byte[] bytes = LogExport.body(Version.line(), now, Journal.tailAll())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, LogExport.FOLDER);
            android.net.Uri uri = c.getContentResolver()
                    .insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return "";
            try (java.io.OutputStream out = c.getContentResolver().openOutputStream(uri)) {
                if (out == null) return "";
                out.write(bytes);
            }
            // The path the system actually reports, as well as the one a person reads: a pull command needs a string
            // that exists on the device, and a constructed path is not the same thing as the provider's own.
            String where = LogExport.FOLDER + "/" + name;
            Journal.line("log: exported " + bytes.length + " bytes to " + where + " uri " + uri);
            return where;
        } catch (Throwable t) {
            Journal.line("log: the export failed: " + Crash.firstLine(t));
            return "";
        }
    }
}
