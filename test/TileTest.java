import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The Quick Settings tile could not be verified on the phone: the shade had no Freeslide tile and there
 * was no way to tell whether it was never declared or simply not added. These checks pin the declaration
 * and the control that asks Android to add it.
 */
public class TileTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) throws Exception {
        String manifest = Files.readString(Path.of("app/src/main/AndroidManifest.xml"), StandardCharsets.UTF_8);
        ok(manifest.contains("android:name=\".VoiceTile\""), "the tile service is declared");
        ok(manifest.contains("android.permission.BIND_QUICK_SETTINGS_TILE"),
                "only Android may bind it");
        ok(manifest.contains("android.service.quicksettings.action.QS_TILE"),
                "it answers the Quick Settings action");
        ok(manifest.contains("android:exported=\"true\""), "it is reachable from the system");

        ok(manifest.contains("android:label=\"Freeslide voice\""), "the shade entry is named after the app");
        Path tile = Path.of("app/src/main/java/com/freeslide/VoiceTile.java");
        ok(Files.exists(tile), "the tile class exists");
        String src = Files.readString(tile, StandardCharsets.UTF_8);
        ok(src.contains("extends TileService"), "it is a TileService");
        ok(src.contains("public void onClick"), "a tap does something");
        ok(src.contains("Freeslide voice"), "the tile's own label names the app too");
        ok(!src.contains("TODO"), "no placeholder in it");

        String setup = Files.readString(Path.of("app/src/main/java/com/freeslide/SetupActivity.java"),
                StandardCharsets.UTF_8);
        ok(setup.contains("requestAddTileService"), "Settings asks Android to add the tile");
        ok(setup.contains("Quick Settings"), "Settings names the tile in words he can find");

        System.out.println("TileTest ok: " + checks + " checks");
    }
}
