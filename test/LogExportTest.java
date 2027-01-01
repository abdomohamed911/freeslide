/**
 * The log could not be read in full on the test phone: the screen shows a window and the clipboard cannot be read
 * back, so every device report was one screenful. The export writes the whole log to a file.
 */
public class LogExportTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        String n = com.freeslide.LogExport.name(1767260000000L);
        ok(n.startsWith("freeslide-log-"), "the export is named as a log");
        ok(n.endsWith(".txt"), "the export is a text file");
        ok(n.contains("-"), "the name carries the moment it was taken");
        ok(!n.contains("/") && !n.contains(" "), "the name is safe as a file name");

        java.util.List<String> lines = new java.util.ArrayList<>();
        lines.add("12:22:26  screen observation #1, com.freeslide, 9 elements");
        lines.add("12:22:56  plan press home key -> blocked");
        lines.add(null);
        String body = com.freeslide.LogExport.body("1.44.60 (127)", 1767260000000L, lines);
        ok(body.startsWith("Freeslide 1.44.60 (127) log"), "the file names the build it came from");
        ok(body.contains("screen observation #1"), "the file holds the lines");
        ok(body.contains("plan press home key -> blocked"), "the file holds every line, in order");
        ok(body.indexOf("screen observation") < body.indexOf("plan press home key"), "the order is kept");
        ok(body.contains("2 line(s)"), "the file says how many lines it holds");
        ok(!body.contains("null"), "a missing line is skipped rather than written as null");
        ok(com.freeslide.LogExport.FOLDER.startsWith("Download/"), "the file lands where it can be pulled off");

        System.out.println("LogExportTest: " + checks + " checks ok");
    }
}
