# The credit ledger could not be read, and why

Round 9, release 1.41.1. This is the fix for the build the user installed (1.41.0-phase1): every
request answered "the credit ledger is not available, so nothing was sent to the model", and the
settings screen said the ledger was not readable in all three tiers.

## What the app did

`CreditStore.get()` was the only way anything asked for the balance. It looked for a context in one
place only:

```java
Context c = SessionService.ctx();
if (c == null) return null;
```

`SessionService.ctx()` is set in the service's `onCreate`, and the service is started by a task, and a
task is only started after the balance check passes. On a phone where no task had run yet, that value
was null, so `get()` returned null for the settings screen and for the first request. Null means "no
trustworthy balance", which the app turns into "the credit ledger is not available". The check that was
supposed to refuse only a damaged ledger refused a perfectly good one, because the store never got far
enough to open the files.

`SetupActivity` reached the same null through `describeLine()`, which is why all three tiers showed the
same line: the tier does not matter when there is no store at all.

## The second way in, for a phone that had files already

`CreditFiles.load` treated "the file exists" as "there is a balance in it". A file that a crash or an
interrupted first write left at zero bytes therefore skipped the first-install rule and went straight
to a refusal. Empty is now read as absent: the first-install rule gets its chance, the balance starts
at zero, and the journal says that is what happened.

## What changed

| File | Change |
| --- | --- |
| `CreditStore.java` | `initApp(Context)` stores the application context; `context()` prefers the running service and falls back to it. `Prefs.init` calls it, so every screen and every service supplies a context at start. `lastFailure` records the exact failing step and path. `diagnose()` and `describeFile()` produce the copyable report. `backupOnUpgrade()` copies an existing ledger and snapshot to `*.before-upgrade.bak` once, before this build reads them. `repair()` copies the refused files to `*.refused-<time>.bak`, removes the originals and starts clean. |
| `CreditFiles.java` | An empty file is absent, not a balance. The note for that case says so in plain words. |
| `Prefs.java` | `CreditStore.initApp(...)` at the end of `init`. |
| `SetupActivity.java` | A "Credit ledger diagnostic" row with a Copy action, and a "Repair the credit ledger" row that appears only when the store is refusing. |
| `test/LedgerAccessTest.java` | New: reproduces the phone's start order in plain Java, including the no-context refusal. |
| `test/CreditFilesTest.java` | Three cases for empty files: empty snapshot alone, both empty, and an empty snapshot beside a real ledger. |
| `test.sh` | Runs the new test and checks that the store is given a context, that the diagnostic and the repair exist, and that an existing ledger is copied before it is read. |

## What the rules still forbid

No balance is invented and nothing is reset silently. A damaged record is still refused, and the
refusal still names the line and the reason. The snapshot is still only a cache: when it disagrees with
the ledger, the ledger wins and the snapshot is rewritten. A snapshot that exists but cannot be read is
replaced from the ledger, never read for a number. The gate still refuses files that exist and cannot
be read.

## What was run, and what was not

Run: `test.sh` (577 ok lines, no failures) and `build.sh` (green, APK built and signed). The new test
reproduces the no-context refusal with the same gate the app calls.

Not run: the app on a phone. The fix is proven at the plain-Java seam the failure came through, not on
the device. The settings diagnostic exists so the next run on a phone says exactly what happened
instead of "not readable".
