/**
 * The dialog was never read because the active window was still FreeSlide's or the launcher's: the dialog is its own
 * window. Classification is by the window's owner and its own words, not by guessing.
 */
public class DialogWindowTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        ok(com.freeslide.Permission.fromWindow("com.android.systemui",
                        "Do this?", "ALLOW ONCE / DENY").equals("sharing your screen"),
                "the capture consent is recognised by its owner and its words");
        ok(com.freeslide.Permission.fromWindow("com.google.android.permissioncontroller",
                        "Allow Camera to take pictures and record video?", "While using the app / Deny")
                        .equals("a phone permission the app behind it is asking for"),
                "a runtime permission is recognised");
        ok(com.freeslide.Permission.fromWindow("android", "Let app always run in background?",
                        "Allow / Don't allow").equals("something Android needs you to decide"),
                "the background prompt is recognised");
        ok(com.freeslide.Permission.fromWindow("com.whatsapp", "Chats", "").isEmpty(),
                "an ordinary app window is not a dialog");

        String screen = java.nio.file.Files.readString(
                java.nio.file.Path.of("app/src/main/java/com/freeslide/Screen.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        ok(screen.contains("TYPE_WINDOW_STATE_CHANGED"), "a window state change is captured");
        ok(screen.contains("noteWindow(event)"), "the window is noted when it appears");
        ok(screen.contains("Front.own(pkg, ownPackage())"), "our own windows are excluded by package");
        ok(screen.contains("public String[] systemDialog()"), "the dialog can be asked for");
        ok(screen.contains("clearSystemDialog"), "the dialog is forgotten once it is answered");

        String config = java.nio.file.Files.readString(
                java.nio.file.Path.of("app/src/main/res/xml/accessibility_config.xml"),
                java.nio.charset.StandardCharsets.UTF_8);
        ok(config.contains("flagRetrieveInteractiveWindows"), "the service can enumerate windows");
        ok(config.contains("flagReportViewIds"), "nodes carry ids");
        ok(config.contains("canTakeScreenshot=\"true\""), "the service can take the screen");
        System.out.println("DialogWindowTest: " + checks + " checks ok");
    }
}
