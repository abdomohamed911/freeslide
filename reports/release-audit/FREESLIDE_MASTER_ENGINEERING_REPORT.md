# FreeSlide master engineering report

Audited commit: `9bd0633`. App version 1.44.56, versionCode 123. Branch `feature/ui-chatgpt`.
Report written 1 January 2027. Owner: Abdelrahman Mohamed. Auditor: the build agent, from source, from the unit
suite, and from the Duzz device rounds relayed by the coordinating agent.

**Why this branch.** The prompt prefers `feature/realtime-agent`. The audit is on `feature/ui-chatgpt` because every
published build, release tag and device round to date lives there, and moving the audited build mid-round would
orphan the release pipeline and the tester's installed evidence. `main` is untouched and nothing has been merged.
The owner can overrule this in one word; the move would then be made as a clean, announced step.

**Evidence labels.** `SOURCE INSPECTED` (file and line at the commit above), `DUZZ DEVICE TEST PASSED` /
`DUZZ DEVICE TEST FAILED` (a round on the Duzz cloud phone, build named, journal line or screenshot),
`OWNER DEVICE` (reported on the owner's own phone), `NOT TESTED` (no round reported it; never a pass),
`BLOCKED` (could not be run on Duzz, reason given).

---

## 0. The first row that passed three times in a row

The core acceptance row passed three consecutive times on a device on 1 January, on 1.44.74 (vc141, `c367b6d`), at
14:47, 14:50 and 14:53. Each of the three: the chat in front, "go home", the launcher in front, the card reading
"DONE · Pixel Launcher · done: Went to the Android home screen.", the bubble reading "Went to the Android home screen.
Result: done (1 action on the phone).", no "Do this?" card, no WAITING_APPROVAL, and no ask line. The in-flight
checkpoints are on the record in each run ("checkpoint: in flight plan press the home button at step 1", then
"checkpoint: in flight key home at step 1"). The drawer passed in the same round (New chat, Recap, Logs, Memory,
Settings, then Chats with four saved chats newest first) and the chip stayed scoped to its own chat.

**DUZZ DEVICE TEST PASSED, three times, 1 January 2027.** This is the first row in the project with three consecutive
passes on a screen, and the reason it is at the top of this report is that it is the standard the rest of the matrix is
now held to.

The root cause it closed is worth keeping in one line: the gate answered in two shapes, `hard:` for a refusal and
`confirm:` for a question, and the caller sliced eight characters off anything that was not `hard:`, so the auto-home
refusal fell into the question branch and the command the app had just refused was offered back as a card. The gate now
speaks exactly those two shapes and a test holds it (`GateAnswerShapeTest`).

---

## 1. Executive Summary

FreeSlide is a working Android phone agent: it reads the screen through an accessibility service, asks a model for
commands, and acts, with a credit ledger, approvals, checkpoints and a live-voice mode. On 1 January the timer task
and the kill-and-stop path both passed on a device, and live voice opened for the first time.

It is not releasable. The cursor the owner asked for draws nothing for scroll, type, enter or open, which his own
screenshot shows; the app's own grounded search returns 404 and falls back; the notification answer still drops
items the payload contains; and a large part of the matrix has no device evidence at all.

**Verdict: NOT READY FOR RELEASE** (section 32 states the rule and the blocking items).

## 2. Current Repository State

143 Java classes, 27,581 lines under `app/src/main/java/com/freeslide/`, 122 test classes under `test/`, four XML
layouts (the screens are built in code), no dependency beyond the Android platform and `org.json`. Build is a shell
script (`build.sh`) with no Gradle, as the owner requires. Tests are a shell script (`test.sh`) that compiles the
Android-free classes and every `test/*Test.java`.

`SOURCE INSPECTED`: `ls app/src/main/java/com/freeslide | wc -l` = 143; `wc -l` = 27581; `ls test/*Test.java | wc -l`
= 122; `ls app/src/main/res/layout | wc -l` = 4.

## 3. Commit and Version Information

- Audited commit `9bd0633`, branch `feature/ui-chatgpt`.
- Version 1.44.56, versionCode 123, from the built APK's badging.
- Published asset `freeslide-1.44.56-debug.apk`, sha256 `e0d587e2455e5c9a5a674a6400a2a47369190cdb17445c4964665942114172c9`,
  downloaded and hashed after upload.
- `test.sh` exit 0, `build.sh` exit 0, from a fresh clone with `TZ=Pacific/Kiritimati`.
- Signing: the same keystore every release has used, so an update installs over the previous build.

## 4. Project Architecture

See `FREESLIDE_ARCHITECTURE_GUIDE.md`: eight diagrams, each with the file and line it was read from. In one line: an
accessibility service reads the screen, a runner drives one model turn at a time, an action layer executes commands
through a safety gate, a ledger pays for every call, and a journal plus a checkpoint file make the whole thing
recoverable.

## 5. Complete Feature Inventory

See `FREESLIDE_FEATURE_MATRIX.md`. It has two columns that are never merged, in code and on a phone, and a blank
device cell means no round has reported it.

## 6. Current FreeSlide Implementation

Java and XML only, minSdk 30, target 35. The task loop is `Runner.java:658`. Commands are parsed and executed in
`Actions.java:34`. The screen read is `Screen.java:690`. Live voice is `Live.java:424` over `Ws.java`. Money is
`Credits.java:278` with `CreditStore`/`CreditFiles`. Recovery is `CheckpointStore.java:60` plus
`MainActivity.recover`. Safety is `Safety.java:27`, `Sensitive.java`, and the ask card in `Overlay.java`.

## 7. Jarvis Architecture Research

Read from `https://github.com/Slim-Hady/Jarvis` at its default branch: a Tauri desktop agent, Rust core in
`src-tauri/src` (26 modules), React UI in `src/`, 178 files. Mechanisms: a background job coordinator with explicit
statuses and an approval channel (`jobs.rs`), a safety gate and phrase-level guards against claimed-but-absent
actions (`agent.rs:1605`, `agent.rs:1649`), screen vision with unchanged-frame skip by pixel diff
(`live_voice.rs`, `computer_control.rs` `compute_frame_diff_pct`), a live screen-sharing toggle
(`set_screen_vision`), rolling conversation memory on disk (`memory.rs`), one Rust state machine (`state.rs`),
offline wake word / Whisper / Piper (`audio/*`), CDP browser control.

## 8. FreeSlide vs Jarvis Comparison

| Mechanism | Jarvis | FreeSlide | Verdict |
| --- | --- | --- | --- |
| Run/job coordinator with statuses and an approval channel | `jobs.rs` | `SessionService`, `Runner`, `Journal.State` | both; FreeSlide's INTERRUPTED, STOPPED and DONE are device-proven |
| Safety gate before an action | `jobs.rs`, `agent.rs` | `Safety.java:27`, `Overlay` ask card | both; the Allow once path is device-proven, send/pay/delete approvals are NOT TESTED |
| Guard against a claimed click that did not happen | `agent.rs:1649` | `Outcome.classify`, `Screen.diff`, `Report.check` | FreeSlide decides from the screen, which is stronger; no phrase guard needed |
| Screen vision with unchanged-frame skip | `live_voice.rs`, `compute_frame_diff_pct` | `Live.java:1008` fingerprint, `MIN_FRAME_MS`, heartbeat | both; FreeSlide's is cheaper |
| Opt-in screen-sharing toggle during a call | `set_screen_vision` | absent | gap, small: recommended |
| Frame withheld when the screen holds a sensitive number | absent | `Live.java:1023` `Outbound.allowImage` | FreeSlide only |
| Rolling conversation memory on disk | `memory.rs` | `Chats`, `Lessons` | both |
| One state machine for assistant state | `state.rs` | `SessionMachine` | both |
| Wake word, offline STT and TTS | `audio/*` | absent | gap, large: not recommended now |
| Web research | `web_research.rs` | `Web`, `Grounded` | both; FreeSlide's grounded path failed on device (404) and its cause was fixed in 1.44.56, not retested |

## 9. Features Recommended for Adoption

1. **Opt-in screen-sharing toggle for a live call** (small, absent here, and it answers a privacy question the owner
   has not asked yet). Estimated cost: one file, one flag, one UI control, half a day.
2. **Read `sessionResumptionUpdate` and reuse the handle** (small, and it makes a dropped call recoverable).
   Estimated cost: half a day, no device test possible on Duzz for a dropped-call case.
3. **Quick Settings tile**: CORRECTED 1 Jan, it exists. `VoiceTile.java` extends `TileService` and is declared in the manifest with `BIND_QUICK_SETTINGS_TILE` and the `QS_TILE` intent filter; the Add button is `SetupActivity.java:416-425`. It is NOT TESTED on a device. The earlier "absent from the source" line was wrong and came from a keyword search rather than a manifest read.

Not recommended: the false-click phrase guard (FreeSlide verifies from the screen, which is stronger), wake word and
offline speech (weeks, untestable on Duzz without a microphone, not asked for).

## 10. Features Implemented

Implemented in this audit's builds, each with a commit: the notification path named and unified (`46ddea3`), the
stored chat answer drawn instead of waiting for Stop (`42567fb`), the second opinion no longer starved by a forced
minimum credit (`ed9d383`), screen reading across every window with the top and bottom bands kept (`c5ce5f7`), the
version visible where the page is drawn plus the grounded call walking models (`249e167`), and the release-audit
files themselves (`6786b65`, `9bd0633`).

## 11. Features Not Implemented and Why

The Quick Settings tile, the resumption handle, and the live screen-sharing toggle are named above with costs. Wake
word and offline speech are out of scope for this pass. Nothing was dropped silently; each is in the roadmap
(section 33) or in the bug tracker as an open build.

## 12. Architecture Changes

None to the architecture itself. The audit changed four behaviours inside it: the chat answer path now clears the
live bubble before rendering, the grounded path walks candidate models instead of latching off on one 404, the
screen read gathers every non-app window and re-keeps the top and bottom bands after a truncated walk, and the
notification text has one builder shared by the question path and the run path.

## 13. Component-by-Component Explanation

- `MainActivity`: the chat, the question path, the task card, recovery on open, the drawer.
- `Runner`: one task, one model conversation, one action at a time; progress guard, checkpoints, the closing report.
- `Actions`: the command vocabulary, the safety gate, the cursor, the result verdict.
- `Screen`: the accessibility service; window walk, element list, gestures, screenshots, the self-observation guard.
- `Model`: any OpenAI-compatible endpoint, chain walking by strength, retries, refusal handling, the second opinion's
  sibling `Decider`.
- `Credits`/`CreditStore`/`CreditFiles`/`Prices`: reservation, settlement at the provider's reported tokens,
  refunds, the daily allowance.
- `Live`/`Ws`/`SessionMachine`/`SessionActivity`: the live call, its setup frame, its state machine and its screen.
- `Safety`/`Sensitive`/`Overlay`: what needs a yes, what is never typed, the ask card.
- `Checkpoint`/`CheckpointStore`/`Interrupted`: the note, the card, RESUME and STOP.
- `Chats`/`Journal`/`Lessons`/`Prefs`: what the phone remembers.
- `NotifSvc`/`HttpApi`/`Grounded`/`Web`: what the phone reads and what it asks the world.

## 14. Agent Execution Lifecycle

Send → the recovery note is written (`MainActivity`, at send) → `SessionService` starts the worker → `Runner` reads
the screen, asks the model, executes one to three commands through `Actions`, journals each result, updates the
checkpoint, and checks progress. A run ends DONE, FAILED, STOPPED or INTERRUPTED, and the report is built by
`Report.build` from the model's closing line, the evidence row and the reason.

## 15. Voice Lifecycle

`SessionActivity` → `Live.start` → TLS socket (`Ws`) → setup frame (`Live.java:424`) → `setupComplete` → audio up,
frames at most once a second with a fingerprint skip and a sensitive-frame check → tool calls run through the same
`Actions` gate → `SessionMachine` drives the orb and the call screen → END CALL or a stop closes the socket.

## 16. Screen Observation and Vision

`Screen.readScreen` walks every window that is not this app's and not an overlay, numbers elements in reading order,
and keeps the controls in the top and bottom 15 per cent when the caps cut the walk. Live vision sends a JPEG
(480 px, quality 45) at most once a second, skipped when the fingerprint has not changed unless a heartbeat is due.

## 17. Action Verification and Recovery

Every command returns a result classified by `Outcome` (SUCCESS, FAILED, UNCERTAIN, TIMED_OUT, CANCELLED), and the
screen diff is compared before and after. A run that loses progress three steps in a row is stopped rather than
left spinning. Recovery is the checkpoint plus the INTERRUPTED card with RESUME and STOP.

## 18. Safety and Approval System

`Safety` decides three groups in code: things that send, pay, book, call, delete or install need a yes; the ask card
offers Allow once, Always, No; a no is honoured and the run either stops or works around it. `Sensitive` blocks
password and card entry. `Outbound` scrubs what leaves the phone and refuses a frame with a sensitive number.
Billing, pricing and the Live tier gate were not touched by this audit.

## 19. Memory and Task Checkpoints

`Chats` (one file, no keys, no network), `Lessons` (short lines tied to a kind of task), `Journal` (the running log
and the state), `CheckpointStore` (the note a run leaves so a restart can pick it up), `Prefs` (settings, encrypted
key storage).

## 20. Model Provider and Credit Flow

The chain is walked strongest-first (`Routing.runChain`), a 429 whose retry delay is five minutes or more marks that
model out for the day, and a busy model's retry wait is capped at two seconds. Every call reserves before it runs
and settles at the provider's reported tokens; a refusal before work is refunded; an unknown outcome stays pending
at the estimate. The second opinion reserves the price itself now, so a free model is not asked for money.

## 21. UI/UX Improvements

The version and versionCode are visible at the top of Settings; a finished run leaves a notice in the shade until
dismissed; a finished card no longer offers PAUSE and STOP; the drawer opens from a sideways swipe in the chat, so a
heads-up notification over the corner cannot lock it; the key screen keeps Save above the keyboard; the wizard says
where the screen-control switch is instead of promising a page this Android will not open.

## 22. Duzz Device Configuration

Rounds ran on a Pixel 6a, Android 16, on the Duzz cloud phone, with the app installed from the published release
asset and the APK hash checked against the published sha256. The phone has no microphone, no rotation control and no
reachable address for the Control API. Owner's own phone: Xiaomi 24117RN76G, Android 16.

## 23. Complete Testing Results

Device evidence as of 1 January 11:43 (each row names the build it was seen on):
- Timer task with the system Clock path: DUZZ DEVICE TEST PASSED, 1.44.49.
- Kill and recovery, STOP: DUZZ DEVICE TEST PASSED, 1.44.44 (10 s kill; a true 9 s kill was not reachable).
- Live voice opening a session: DUZZ DEVICE TEST PASSED, 1.44.49 (microphone audio NOT TESTED, no mic).
- Chat answer no longer hanging: DUZZ DEVICE TEST PASSED, 1.44.55.
- Chat storage new/rename/delete/survive: DUZZ DEVICE TEST PASSED, 1.44.42.
- Wizard screen-control step and key landing, Save above the keyboard: DUZZ DEVICE TEST PASSED, 1.44.45 and 1.44.52.
- Drawer from a sideways swipe: DUZZ DEVICE TEST PASSED, 1.44.43.
- Notification reader: DUZZ DEVICE TEST FAILED in part (payload right, answer compressed), 1.44.55.
- Settings version string: DUZZ DEVICE TEST FAILED, 1.44.55; fixed in 1.44.56, NOT TESTED since.
- Live Google search: DUZZ DEVICE TEST FAILED (404), 1.44.55; cause fixed in 1.44.56, NOT TESTED since.
- Everything else in the matrix: NOT TESTED. The full pass/fail/blocked counts are in `FREESLIDE_DUZZ_QA_REPORT.md`
  and are filled only from rounds.

## 24. Bugs Found

Tracked in `FREESLIDE_BUG_TRACKER.md`, with severity, evidence and state. The four highest: the cursor draws nothing
for scroll/type/enter/open (OWNER DEVICE), the grounded search 404 (DUZZ), the notification answer dropping items
(DUZZ), and the timer's own words still reading as "(no words in it)" (DUZZ, payload line).

## 25. Root Cause Analysis

Each open bug in the tracker carries its cause, in one paragraph, in the same place. Three this week were the same
class of mistake: a fix applied to a function the running path does not call (the notification reader's two
functions, the version line added before the page was cleared).

## 26. Fixes and Commit References

`46ddea3` notification path unified and journalled; `42567fb` stored answer drawn, version in the journal;
`ed9d383` second opinion not starved (`SecondCost`); `c5ce5f7` screen read across windows with the band pass;
`249e167` version where the page is drawn, grounded walk, chat answer rule; `6786b65` architecture and feature
inventory; `9bd0633` the six deliverable names and the Jarvis comparison. Earlier builds: 1.44.41 self-observation
guard, 1.44.43 STOP, 1.44.44 crash fix, 1.44.48 system timer, 1.44.49 live setup shape.

## 27. Performance Results

Measured, from journals and round reports:
- Model step time on `gemini-3.5-flash-lite`: 2.4 to 5.9 s per step (1.44.42 round).
- Model step time on `gemini-4-hydrogen`: 15 s and 59 s per step in the same run.
- One search answer: 28 s end to end, of which the "Checking dates" bubble cleared at 26 s (1.44.55).
- One run spent 437 s on a single step because three models refused in turn (503, timeout, timeout) before one
  answered.
- The system-timer task: 12 s end to end, one step (1.44.49).
- Live frames: at most one per second, 480 px wide, quality 45; unchanged frames skipped by fingerprint.

Not measured: app start time, memory use, battery, CPU, APK install time, network bytes per answer. No figure for
those appears anywhere in this report.

## 28. Security and Privacy Audit

- Keys are stored encrypted in `Prefs`; no key is written to the journal, a commit or a release note.
- `Outbound` scrubs what leaves the phone and refuses a Live frame that carries a sensitive number.
- `Sensitive` blocks password and card entry; a password field is never typed into.
- The Control API refuses an unverified task and asks `Safety` on every acting endpoint.
- Safety, approvals, billing and the Live tier gate were not weakened by this audit.

Not measured: no penetration test, no traffic analysis beyond reading the code, no third-party dependency audit
(there are no third-party dependencies).

## 29. Android Compatibility

minSdk 30, target 35. Seen working on Android 16 (Pixel 6a on Duzz, Xiaomi on the owner's phone). Android 15, 14,
13 and 12 are NOT TESTED. The edge-to-edge insets, the notification listener and the accessibility service all use
APIs available at 30, but that is a reading of the code, not a device result.

## 30. Known Limitations

The Duzz phone has no microphone, no rotation control and no reachable address, so live-voice audio, landscape and
the Control API cannot be tested there. Live voice needs the owner's key and his own phone. Provider quota ran out
twice during rounds and forced the weakest model; a run's speed is therefore partly the provider's weather.

## 31. Remaining Risks

1. A fix that lands on a path the running code does not execute. This happened three times this week and is the
   single largest process risk in this project.
2. Provider quota: every strong model was 429 with a retry delay of hours, which pushes every run onto the weakest
   model and makes step timings unrepresentative.
3. The cursor gap is a product promise not kept, and it is the owner's own observation.
4. No device evidence for a large part of the matrix, so the true failure rate is unknown.

## 32. Release Readiness Assessment

**NOT READY FOR RELEASE.**

The rule the prompt sets: the verdict can never be READY FOR RELEASE while an unresolved critical or high-severity
issue is open. Open and critical or high: the cursor draws nothing for scroll, type, enter or open (OWNER DEVICE,
critical: it is the feature the owner asked for by name); the grounded search 404 (high, fixed in 1.44.56 and not
yet retested); the notification answer dropping items (high, prompt rule added, not retested); the timer's own words
unread (high). Add the unverified matrix and the verdict cannot be anything else.

What would change it: a round on 1.44.56 or later in which the cursor moves for scroll, type and swipe; the grounded
search names a model that answers; the notifications answer names every item the payload holds; and the matrix rows
with no evidence are either run or recorded as limitations.

## 33. Next Development Roadmap

1. Cursor for scroll, type, enter and open, plus a minimum travel time and an idle dot (`Actions.pointsFor`).
2. Retest 1.44.56's three fixes on a device: version in Settings, grounded walk, notification answer.
3. The notification layout read for a running timer, held until the tester's payload line arrives.
4. The opt-in screen-sharing toggle for a live call.
5. Read `sessionResumptionUpdate` and reuse the handle.
6. Quick Settings tile (exists in source; NOT TESTED).
7. The matrix rows with no evidence: landscape, light theme, font scale, the Control API, approvals for send, pay
   and delete, memory lessons after a real task.
8. The log card that does not scroll, once the tester says which view he dragged.

## P0 status, 1 January 2027, 14:25

This is the section to read first. It separates the three things that get confused in a hurry: what a device has
actually shown, what only a test has shown, and what nobody knows yet.

### Device verdicts that exist

| Row | Build | Verdict | Evidence |
| --- | --- | --- | --- |
| Chat screen to Android home, FreeSlide in front | 1.44.70 | **DUZZ DEVICE TEST PASSED**, one clean repetition | launcher in front at 13:55:10, card "DONE · Pixel Launcher · done: On the Android home screen." at 13:56:33, nothing asked |
| The same row, repetition 2 | 1.44.70 | **INCONCLUSIVE**, not failed | two `SocketTimeoutException`s and one 307 second step: the model, not the app |
| Settings top line shows the version | 1.44.56 | **DUZZ DEVICE TEST PASSED** | "Freeslide 1.44.56 (123)" without scrolling |
| The gate refusing an action on FreeSlide's own screen | 1.44.59 | **DUZZ DEVICE TEST PASSED** as evidence of the fault | "blocked: this is Freeslide's own screen..." fired at 12:22:56, then the same run escaped with the home key |
| Log paging | 1.44.70 | **DUZZ DEVICE TEST PASSED** | "page 1 of 2", "page 2 of 2 (30 line(s) newer)", a complete journal from screenshots |
| Live voice ending on a dropped connection | 1.44.59 | **DUZZ DEVICE TEST FAILED** | reader threw `SocketException` three seconds after a successful resume |
| The connection test while the tier is Unknown | 1.44.73 | **DUZZ DEVICE TEST PASSED** | "paid requests are switched off, so nothing was spent" |
| A stop under an approval card | 1.44.73 | **DUZZ DEVICE TEST PASSED** | "stopped by the owner, which is not a denial", BLOCKED STOPPED |
| A new chat's chip shows its own state | 1.44.73 | **DUZZ DEVICE TEST PASSED** | a new chat showed idle, with nothing carried over |
| The core row, chat to home to done, three consecutive times | 1.44.74 | **DUZZ DEVICE TEST PASSED (3 of 3)** | the launcher in front, done carrying its name, no card, no ask line, in all three |
| A system dialog parks the run instead of stopping it | 1.44.75 | **NOT TESTED** | the 1.44.74 round proved the run had already stopped at step 0; `Park` removes that stop |
| Kill recovery | 1.44.75 | **BLOCKED** | the test task stopped itself on the stall guard ("no progress ... 3 steps in a row"), so there was nothing left to interrupt; the guard behaved correctly |

### Code complete with a test, and no device verdict

- The approval shortcut now checks the screen, the task and the 60 second limit (`65a9e6a`).
- Navigation is never an approval; a stop is never a denial; the connection test is allowed while the tier is Unknown;
  declaring Paid with paid requests off says so (`65a9e6a`, `5ea9fff`, `1c7ae97`, `05ca91d`).
- The approval card's logged position is in tap space, and the card is finger-only by decision (`5ea9fff`,
  `docs/KNOWN_LIMITATIONS.md`).
- `done`, `fail` and `stop` are bookkeeping and never gated (`1c7ae97`).
- The grid for an element-free screen, the picture difference, and a resumed run that reads the screen before acting
  (`38f5191`).
- The chip is scoped to its own run (`5950521`).
- One authoritative state with the live axis, and one label on every surface (`2b303e5`, `f1406c2`).
- The dialog named from the window event, the window list, and at the checkpoint pickup (`47564d8`, `560ecfe`).

### Still unknown, and honest about it

- Whether a permission dialog now produces the waiting line on a device. The last three attempts did not, and the
  reason was finally found to be structural rather than a missing detector: every mechanism hung off the observation
  path and the run in that row never observed. That fix has not been seen on a phone.
- Send, pay and delete approvals: a human test by decision, because the card cannot be pressed by anything automated.
- The cursor on a device. The code draws a path for every action; no screenshot has shown it since.
- Live voice with another app in front after the reconnect fixes. It failed on 1.44.59 and has not been re-run.
- The perception engine (P2) and screen sharing (P4) have not started.

### The lesson this section records

Three separate failures today had one shape: a fix landed on a function the running path does not call, or a mechanism
hung off a path the situation never reaches. The dialog row is the clearest case: the event fired, the window list would
have answered, and nothing asked either because the run was parked. The fix is not another detector; it is one method with
every caller named and a test that proves each caller exists.
