import com.freeslide.Dialogs;

import java.util.Arrays;
import java.util.List;

/** The screen that is not the task: a permission prompt, an install prompt, a system dialog. */
public class DialogsTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        List<String> allowDeny = Arrays.asList(
                "#1 [Button] \"Allow\" @10,20 click", "#2 [Button] \"Don't allow\" @10,60 click");
        String n = Dialogs.note("com.android.permissioncontroller", allowDeny);
        check("a permission prompt is named", n.contains("permission"), n);

        String inst = Dialogs.note("com.android.packageinstaller", Arrays.asList("#1 [Button] \"Install\""));
        check("an install prompt is named", inst.contains("install"), inst);

        String dialog = Dialogs.note("com.android.systemui",
                Arrays.asList("#1 [Button] \"OK\"", "#2 [Button] \"Cancel\""));
        check("a system dialog is named", dialog.contains("system dialog"), dialog);

        String update = Dialogs.note("com.android.systemui",
                Arrays.asList("#1 [Button] \"Restart\"", "#2 [Text] \"Update\""));
        check("an update prompt is named", update.contains("update"), update);

        String none = Dialogs.note("com.android.settings",
                Arrays.asList("#1 [Button] \"Wi-Fi\"", "#2 [Button] \"Bluetooth\""));
        check("an ordinary screen is not a dialog", none.isEmpty(), none);

        String arabic = Dialogs.note("com.example.app",
                Arrays.asList("#1 [Button] \"السماح\"", "#2 [Button] \"رفض\""));
        check("an Arabic permission dialog is named", !arabic.isEmpty(), arabic);

        check("an empty screen is not a dialog", Dialogs.note("", Arrays.asList()).isEmpty(), "not empty");
        check("a null list does not throw", Dialogs.note("com.android.settings", null).isEmpty(), "not empty");

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
