import com.freeslide.AppMatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Opening the app the owner meant, and asking when a name fits more than one. */
public class AppMatchTest {

    private static int passed = 0, failed = 0;

    private static void check(String what, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + what);
        } else {
            failed++;
            System.out.println("  FAIL  " + what);
        }
    }

    private static List<AppMatch.App> phone() {
        List<AppMatch.App> l = new ArrayList<>();
        l.add(new AppMatch.App("com.android.camera2", "Camera"));
        l.add(new AppMatch.App("com.camscanner.app", "CamScanner"));
        l.add(new AppMatch.App("com.google.android.apps.photos", "Photos"));
        l.add(new AppMatch.App("com.freeslide.target", "Target"));
        l.add(new AppMatch.App("com.whatsapp", "WhatsApp"));
        return l;
    }

    public static void main(String[] args) {
        System.out.println("-- AppMatchTest");

        AppMatch.Result r = AppMatch.resolve("Camera", phone());
        check("an exact name opens that app", "com.android.camera2".equals(r.pkg));

        r = AppMatch.resolve("camera", phone());
        check("the same name in another case opens it too", "com.android.camera2".equals(r.pkg));

        r = AppMatch.resolve("com.freeslide.target", phone());
        check("a package name opens that package", "com.freeslide.target".equals(r.pkg));

        r = AppMatch.resolve("cam", phone());
        check("a name that fits two apps picks neither", r.pkg == null);
        check("and it says so", r.ambiguous());
        check("and it lists both", r.candidates.size() == 2
                && r.candidates.get(0).contains("= com.")
                && r.candidates.get(1).contains("= com."));

        r = AppMatch.resolve("Photo", phone());
        check("a name that fits one app opens it", "com.google.android.apps.photos".equals(r.pkg));

        r = AppMatch.resolve("calendar", phone());
        check("a name no app has opens nothing", r.pkg == null && !r.ambiguous());

        r = AppMatch.resolve("", phone());
        check("an empty name opens nothing", r.pkg == null && !r.ambiguous());

        r = AppMatch.resolve("Target", new ArrayList<>());
        check("no installed apps opens nothing", r.pkg == null && !r.ambiguous());

        // The old behaviour, for the record: the first app whose name contains the query.
        String oldPick = null;
        for (AppMatch.App a : phone()) {
            if (a.label.toLowerCase().contains("cam")) {
                oldPick = a.pkg;
                break;
            }
        }
        check("the old rule would have opened " + oldPick + " for \"cam\", which is the bug",
                "com.android.camera2".equals(oldPick) || "com.camscanner.app".equals(oldPick));

        System.out.println();
        if (failed > 0) {
            System.out.println("AppMatchTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("AppMatchTest: " + passed + " passed, 0 failed");
    }
}
