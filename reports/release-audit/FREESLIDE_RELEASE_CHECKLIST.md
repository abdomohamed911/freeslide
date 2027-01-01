# FreeSlide release checklist

Sixteen items. A box is only ticked when the evidence exists in this repository or in a device round, and the
evidence is named next to it. Nothing here claims Play Store approval or policy compliance; that is outside what this
audit can establish.

| # | Item | State | Evidence |
| --- | --- | --- | --- |
| 1 | Build reproducible from a fresh clone | PASS | `test.sh` exit 0 and `build.sh` exit 0 from a fresh clone at `9bd0633`, `TZ=Pacific/Kiritimati` |
| 2 | Version and versionCode in one place, matching the APK | PASS | `Version.java` 1.44.56 / 123; badging of the built and of the downloaded asset both 123 / 1.44.56 |
| 3 | Signing key stable across releases, so updates install | PASS | every release signed with the same keystore; the owner has installed consecutive builds over each other |
| 4 | Manifest declares only the permissions the app uses | PASS with a note | INTERNET, POST_NOTIFICATIONS, RECORD_AUDIO, foreground-service kinds, QUERY_ALL_PACKAGES, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, SET_ALARM; QUERY_ALL_PACKAGES is needed to resolve app names and should be justified in the store listing |
| 5 | Privacy: no key, chat or screen text leaves the phone except what the model needs | PASS by inspection | `Outbound` scrubbing, `Sensitive`, Live frame withholding; NOT independently audited |
| 6 | Security: acting Control API endpoints ask Safety and refuse unverified tasks | PASS | `HttpApi`, `Safety`, `ControlApiTest`; NOT TESTED on a device (no reachable address on Duzz) |
| 7 | Crash testing: a mid-run kill, a resume, a stop | PASS | 1.44.44: kill at 10 s, INTERRUPTED card, RESUME, STOP; the resume crash of 1.44.43 is fixed and device-verified |
| 8 | Device compatibility | PARTIAL | Android 16 on a Pixel 6a (Duzz) and a Xiaomi (owner). Android 15 and below NOT TESTED. minSdk 30 |
| 9 | Performance | PARTIAL | step timings and one answer timing measured (section 27); start time, memory, battery, bytes per answer NOT MEASURED |
| 10 | UI quality | FAIL | the cursor draws nothing for scroll/type/enter/open (owner's frame); the log page does not scroll; the notification answer drops items |
| 11 | Billing correctness | PASS with an approval note | the ledger reserves, settles at the provider's number, refunds a refusal before work and leaves an unknown pending; the second opinion's forced minimum was a bug and is fixed. No pricing or billing rule was changed without the owner |
| 12 | Regression: the unit suite | PASS | 122 test classes, `TESTS PASSED` at `9bd0633` |
| 13 | Regression: the device rows that passed before | PASS for the rows re-run | timer, kill/stop, live-voice open, chat storage, wizard, drawer; the rest NOT re-run |
| 14 | Release notes | PASS | each release body names the change and the build it is from |
| 15 | Store assets (icon, screenshots, description, privacy policy) | NOT DONE | no store assets exist in the repository and no privacy policy is published |
| 16 | Remaining blockers before release | OPEN | B1 cursor, B2 grounded 404 (fixed, not retested), B3 notification answer (fixed, not retested), B4 timer words, B8 log scrolling, plus the NOT TESTED matrix |

## Builds that exist but are not releases

| Build | Commit | What it carries | State |
| --- | --- | --- | --- |
| 1.44.57 (124) | `5209385` | live socket guard: a replaced socket is inert | unverified candidate |
| 1.44.58 (125) | `574868e` | cursor path for scroll, a dot for open/key/wait/done | unverified candidate |
| 1.44.59 (126) | `37f693b` | grounded walk on 429/5xx/no response; "answer:" line for an empty write-up | unverified candidate |
| 1.44.60 (127) | `d9fb390` | navigation: back and recents allowed from our own screen, auto-home on a non-navigation action there | unverified candidate, the tester's nav row |
| 1.44.61 (128) | `d967557` | a dropped live connection is resumed, not the end of the call; Export log to a file | unverified candidate |

None of these is a release. Each is a candidate for one device row, and each is described as such in its own release notes.

**Verdict: NOT READY FOR RELEASE.** Items 10 and 16 are open, and the rule this audit follows is that the verdict
cannot be READY while a critical or high-severity issue is open.
