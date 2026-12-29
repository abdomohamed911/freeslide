import com.freeslide.Durable;

import java.util.ArrayList;
import java.util.List;

/**
 * A record is only a record when it is on the disk.
 *
 * The write and the sync are injected separately, so both failures are exercised: a full disk, and a
 * write that reached the page cache but not the platter. Either way the append reports that the record
 * is not durable, and the caller refuses to run the request.
 */
public class DurableTest {

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (ok) {
            System.out.println("ok " + what + ": " + detail);
        } else {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    /** A disk that can be told to fail at the write or at the sync. */
    static final class Disk implements Durable.Sink {
        String ledger = "";
        final List<String> backedUp = new ArrayList<>();
        boolean failWrite = false;
        boolean failSync = false;
        int writes = 0;
        int syncs = 0;

        public String readAll() {
            return ledger;
        }

        public void appendLine(String line) throws Exception {
            writes++;
            if (failWrite) throw new java.io.IOException("no space left on device");
            if (failSync) {
                syncs++;
                throw new java.io.IOException("the sync failed");
            }
            syncs++;
            ledger = ledger + line + "\n";
        }

        public void replaceAll(String text) throws Exception {
            writes++;
            if (failWrite) throw new java.io.IOException("no space left on device");
            if (failSync) {
                syncs++;
                throw new java.io.IOException("the sync failed");
            }
            syncs++;
            ledger = text;
        }

        public void backup(String text) {
            backedUp.add(text);
        }
    }

    static final String REC = "{\"kind\":\"settle\",\"id\":\"a\",\"at\":1,\"day\":\"2026-12-29\",\"credits\":10,\"microUsd\":0}";

    public static void main(String[] a) {
        // 1. A healthy append is written and synced.
        {
            Disk d = new Disk();
            Durable.Done done = Durable.append(d, REC, 2);
            check("a healthy append is written", done.written, "written");
            check("and synced", d.syncs == 1, "syncs " + d.syncs);
            check("and the record is on the ledger", d.ledger.contains("\"id\":\"a\""), d.ledger.trim());
        }

        // 2. The write fails: nothing is claimed, and the caller is told.
        {
            Disk d = new Disk();
            d.failWrite = true;
            Durable.Done done = Durable.append(d, REC, 2);
            check("a failed write is reported as not written", !done.written, "not written");
            check("and the reason names the failure", done.note.contains("could not be written"), done.note);
            check("and nothing is left on the ledger", d.ledger.isEmpty(), "empty");
        }

        // 3. The sync fails: the record may be in the cache but it is not durable, so it is not claimed.
        {
            Disk d = new Disk();
            d.failSync = true;
            Durable.Done done = Durable.append(d, REC, 2);
            check("a failed sync is reported as not written", !done.written, "not written");
            check("and the reason is in the note", done.note.contains("could not be written"), done.note);
        }

        // 4. A torn tail: the bytes are kept, the ledger is repaired, and the new record follows.
        {
            Disk d = new Disk();
            d.ledger = REC + "\n{\"kind\":\"reserve\",\"id\":\"r1\",\"at\":2,\"day\":\"2026-12-29\",\"credits\":4";
            String next = "{\"kind\":\"settle\",\"id\":\"b\",\"at\":3,\"day\":\"2026-12-29\",\"credits\":1,\"microUsd\":0}";
            Durable.Done done = Durable.append(d, next, 4);
            check("the repair is reported as written", done.written, "written");
            check("the old bytes were kept", d.backedUp.size() == 1 && d.backedUp.get(0).contains("\"credits\":4"), "kept");
            check("the ledger was replaced rather than appended to", d.ledger.contains("\"kind\":\"hold\"")
                    && d.ledger.contains("\"id\":\"b\""), d.ledger.trim());
            String lastLine = d.ledger.trim();
            lastLine = lastLine.substring(lastLine.lastIndexOf('\n') + 1);
            check("the new record is the last line", lastLine.contains("\"id\":\"b\""), lastLine);
            check("and the note explains the repair", done.note.contains("cut off"), done.note);
        }

        // 5. Corruption before the end refuses the append and writes nothing.
        {
            Disk d = new Disk();
            d.ledger = REC + "\nthis is not a record\n" + REC + "\n";
            Durable.Done done = Durable.append(d, REC, 4);
            check("a corrupt ledger refuses the append", done.refused && !done.written, "refused");
            check("and nothing was written", d.writes == 0, "writes " + d.writes);
            check("and nothing was backed up", d.backedUp.isEmpty(), "no backup");
        }

        // 6. An empty record is refused rather than written.
        {
            Disk d = new Disk();
            Durable.Done done = Durable.append(d, "   ", 4);
            check("an empty record is refused", done.refused && !done.written, "refused");
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
