# Gap analysis: from screenshot-reply-act to a real-time phone agent

Step 0 of the five-stage directive, written before any code. Branch `feature/realtime-agent`, cut from
`c4e3064` (1.41.1). Nothing is merged and no source file is changed by this round.

Verdicts: **done**, **partial**, **unreliable**, **missing**, **impossible on Android**,
**provider-dependent**. Every line names the file and method that proves it.

The verdicts below are the state of the tree **when this audit was written** (`c4e3064`). The round after
it changed some of them; where it did, the stage says what changed and the commit that changed it.

---

## 1. What I ran

`bash test.sh` on this tree: **passed**. 50 suites, 577 `ok` lines, no failures, exit 0. The last five
lines are the new structural checks for the 1.41.1 ledger work, all `ok`.

`build.sh` was not re-run this round; the tree is identical to the one that built the published
1.41.1 APK apart from this document.

## 2. Settings: is there a working "Paid requests" switch?

**No. It does not exist.** Plainly: the app has the storage for it and no way for him to set it.

- `Prefs.paidEnabled()` reads the flag, default `false` (`Prefs.java:357`).
- `Prefs.setPaidEnabled(boolean)` writes it (`Prefs.java:361`) and **has no caller anywhere in the app**.
  `grep -rn setPaidEnabled app/src/main/java` returns the definition and nothing else.
- No layout mentions paid (`grep -rni paid app/src/main/res` returns nothing). The switches that exist
  are `askRisky` and `cleanMode` (`SetupActivity.java:113-120`), plus the relay and API switches.
- Consequence: `Routing.eligible(model, Prefs.paidEnabled(), ...)` (`Routing.java:17`) is always called
  with `false`, so **no paid model can ever run**, and `Credits` keeps refusing paid spending
  (`Credits.java:303`). The billing-tier row cycles Free/Paid/Unknown but that is a different flag
  (`Prefs.billingTier()`), and it changes the price model, not whether paid requests are allowed.

That is a control he asked for that does not exist, and it is the reason "Paid: every model is charged"
can be shown while nothing paid can happen.

**This is not the cause of the failure he saw in all three tiers.** That failure was the credit ledger's
context bug: `CreditStore.get()` took its context only from the running session service, so before any
task had run the store was never asked to open the files at all, and every tier showed the same "not
readable" line. It is fixed in main at `c4e3064` and shipped in 1.41.1. The missing switch is a separate
bug with a separate cause, and nothing here should be read as saying otherwise.

## 3. One real task, end to end

Goal typed in the app: *"turn on Wi-Fi"*. Every hop, in order:

| # | Hop | Where |
| --- | --- | --- |
| 1 | The button is pressed and the text is read | `MainActivity` (the send click) → `MainActivity.java:510` `SessionService.start(this, pendingGoal, "", pendingChat)` |
| 2 | The service is started as a foreground service | `SessionService.onStartCommand` (`SessionService.java:120`), action `start` |
| 3 | The run begins on its own thread | `SessionService.onStartCommand` → `new Thread(new Runner(chat, goal, plan), "run")` |
| 4 | The loop starts: prompt, history, task, lessons | `Runner.run` (`Runner.java:438`) |
| 5 | The screen is read as a numbered list | `Runner.observation(long)` (`Runner.java:793`) → `Screen.dump()` (`Screen.java:488`) → `Screen.readScreen()` (`Screen.java:530`) |
| 6 | The reading becomes one observation with an id and a time | `Screen.record(long)` (`Screen.java:497`) → `Observation` (`Observation.java`), journaled once per read |
| 7 | The text is scrubbed and assembled for the model | `Runner.run` → `Convo.observation(goal, text)` (`Convo.java:50`) → `Outbound.text(...)` (`Outbound.java:101`) |
| 8 | The model is called, streamed, reserved first | `Model.send(msgs, cb)` (`Model.java`) — the reserve happens before the call, through `CreditStore` |
| 9 | Each line of the answer is executed as it arrives | `Model.Cb.onDelta` → `Runner.handleLine` (`Runner.java:173`) |
| 10 | The command passes the app's own gate | `Actions.exec(raw)` (`Actions.java:189`) → `Actions.gate(...)` (`Actions.java:121`) → `Policy.of(...)`/`Policy.mustAsk` and `Guard.check(...)` |
| 11 | A risky command asks him first | `Actions.exec` → `Overlay.confirm(ctx, reason)` (`Overlay.java:455`) |
| 12 | The command runs on the phone | `Actions.run(...)` (`Actions.java:328`) → `Screen.press(id, hold)` (`Screen.java:906`) → `AccessibilityNodeInfo.ACTION_CLICK`, or `Screen.tap(x, y)` (`Screen.java:878`) |
| 13 | It waits for the screen to settle, then checks it changed | `Screen.awaitSettled(180, 1000)` (`Screen.java:1295`) and `Screen.signature()` (`Screen.java:812`) compared before and after, in `Actions.exec` |
| 14 | The verdict is one word, not prose | `Outcome.classify(result)` (`Outcome.java:20`) → `Journal.outcome(...)`, and the line goes back to the model in `Actions.OBS` |
| 15 | The next step carries what happened | `Runner.observation` → `Actions.OBS`, `Screen.diff(...)` (`Screen.java:1312`) |
| 16 | A picture, only if asked | `Runner.handleLine` sets `Actions.pendingShot`; `Runner.run` calls `Screen.screenshotJpeg(900, 60, true)` |
| 17 | The second opinion is asked, off to the side | `Decider.ask(...)` (`Runner.java:732`) → `Decider` (`Decider.java`), its own reserve and settle |
| 18 | The run ends and he is told | `Report.check(...)` (`Report.java`) → `Journal.said(chatId, report(...))` (`Runner.report`, `Runner.java:65`) |

That is one model round trip per step, one action per step, and one extra model call per step for the
second opinion.

## 4. Stage 1: screen understanding

| Requirement | Verdict | Proof |
| --- | --- | --- |
| One screen object with size, orientation, foreground app, elements, source, timestamp, observation id | **partial** | `Observation.java` has `id`, `capturedAtMs`, `rotationDegrees`, `width`, `height`, `foregroundPackage`, `elements`. It has **no element list** (those stay in `Screen.nodes`/`labels`, mutable and shared) and **no source** (tree vs picture). Built by `Screen.record(long)`. |
| Cheap local change detection, so identical screens are not re-processed or re-sent | **partial** | `Screen.signature()` and `Screen.diff(before, after)` exist, and `Runner.run` counts `sameSig`. But `Runner.observation` calls `Screen.dump()` every step and the whole dump is sent every step even when nothing changed. The diff is an extra line, not a gate. |
| Never tap coordinates from an outdated observation | **unreliable** | `Actions.gate` (`Actions.java:134`) checks staleness only when `id > 0`. `tap X Y`, `swipe`, `drag` carry no id, so an old coordinate is never refused. |
| Three levels: local change check, tree, picture to a vision model only when the tree is not enough | **partial** | Tree always: `Screen.readScreen()`. Picture only on request (`Actions.pendingShot`) or in Live. There is no rule that asks for a picture because the tree was thin, and no level-1 gate. |
| Accessibility screenshots to start with | **done** | `Screen.screenshotJpeg` (`Screen.java:1437`) uses `AccessibilityService.takeScreenshot` and `getHardwareBuffer()`. No MediaProjection anywhere in the tree (`grep -rn MediaProjection` is empty), so no extra permission and nothing to explain. |
| MediaProjection only if measurements prove accessibility too slow | **not measured** | No device timing exists (see §7). Nothing to decide yet. |
| On-device OCR, optional | **missing, and optional** | No OCR in the tree, no dependency. Only worth adding if he asks. |

**Changed since this audit:** a reading now owns its element list and its fingerprint
(`Observation.java`), a step that finds the same screen reuses the reading and sends one line instead of
the whole list (`Screen.observe`, `Observe.reuse`, `Runner.observation`), a command is checked against the
list it came from rather than against a counter (`Observe.outdated`, `Actions.gate`), and a tree with
fewer than five labelled elements gets a picture with the numbers drawn on it (`Observe.needsPicture`).
The "never tap coordinates from an outdated observation" row is now done for every command that names
something it saw in a list, coordinates included.

**A bug this audit found, now fixed:** `Screen.clearSetupScreen` read the screen on every single command,
which advanced the element numbering before the gate looked at it, so the stale-number check added earlier
the same day refused **every** press with an element number. In the published 1.41.0 and 1.41.1 that check
could never pass. It is fixed by the reading above: a re-read only happens when the screen really changed,
and the check is against the list rather than the counter.

## 5. Stage 2: reliable actions

| Requirement | Verdict | Proof |
| --- | --- | --- |
| Each action has an id, a task id, a timeout, and a state | **missing** | `Actions.exec(String)` has no id and no timeout. The task exists only as `chatId` in `Runner`. The state is a returned string classified by `Outcome.classify` into `Outcome.Kind {SUCCESS, FAILED, UNCERTAIN, TIMED_OUT, CANCELLED}` (`Outcome.java:13`) — a verdict, not a lifecycle, and nothing is stored per action. |
| Verification by gesture callback plus a fresh observation | **partial** | `Screen.press` returns `"pressed"` only when `ACTION_CLICK` returned true (`Screen.java:920`). Then `Actions.exec` waits with `awaitSettled(180, 1000)` and compares `Screen.signature()`, which does a fresh tree read (`getRootInActiveWindow`, up to 200 nodes). That fresh read is **not recorded as an Observation**: no id, no time, so it cannot be pointed at later. |
| Element actions preferred, coordinates as fallback | **done** | The system prompt says prefer `press N` (`Runner.SYSTEM`); `Screen.press` falls back to `tap(centerX, centerY)` only when no clickable node is found (`Screen.java:924`). |
| Bounded retries and classified failures | **partial** | `Actions.capFor(cmd)` and the `kindFails` map with `deadKind` bound retries per command kind, and the result is classified. The retry itself is chosen by the model reading text; the app does not retry an action on its own. |

## 6. Stage 3: task loop and recovery

| Requirement | Verdict | Proof |
| --- | --- | --- |
| Observe, plan, act, verify | **done, as a text loop** | `Runner.run` (`Runner.java:438`): observation, `Model.send`, `Actions.exec`, signature check, `Report.check`. One model call per step. |
| Replan on an unexpected screen, a dialog, a permission prompt | **partial** | There is a `stale` hint from `Decider` (`Decider.Say.stale`), the route change on `Actions.noChange >= 2` (`Runner.run`, `ROUTES`), and the "stuck" note in `Runner.observation`. There is no detection of a dialog or a permission prompt as such; it depends on the model reading the text. |
| A small checkpoint: goal, plan, last confirmed action, pending action, no screenshots | **missing** | `Journal.setState` (`Journal.java:188`) writes nothing to disk; it sets two volatile fields and calls listeners. No file holds the goal, the plan or the last action. There is no `BOOT_COMPLETED` receiver in the manifest. `SessionService.onStartCommand` can only continue a run inside the same process. |
| After a restart, observe first and never blindly repeat a send, payment or delete | **missing** | With no checkpoint there is nothing to resume, so nothing repeats — but there is also no protection if the process dies in the middle of a risky action, and no record that one was in flight. |

## 7. Stage 4: his control

| Requirement | Verdict | Proof |
| --- | --- | --- |
| Pause and Stop always reachable | **partial** | Stop: the overlay bar (`Overlay.java:130` → `SessionService.stopFromOverlay`) and the notification (`SessionService`, `updateNotification`). Resume: the notification. Pause: only on the **call screen** (`SessionActivity.java:156`), where it pauses the microphone (`Live.pauseListening`), and the automatic pause on a fatal model error (`Runner.run`, the `r.fatal` branch), resumed from the notification. A text task has no Pause button. |
| Stop cancels queued actions and the request in flight | **partial** | `Runner.stop()` sets the flag; `Model.send` checks `cb.stopped()` and disconnects (`Model.java:421`, `:512`). A command already inside `Actions.exec` is not interruptible and finishes its settle wait. |
| A new instruction cancels the old plan, and no old action may run after it | **partial** | `Runner.drainInbox()` is read at the top of a step only (`Runner.run`). Commands streaming in from the current reply are executed before it is read. There is no plan object to cancel: the "plan" is prose in the conversation. |
| Best-effort detection that he took over | **missing** | Nothing reads a touch or a focus change as "he is using it". `Screen` sees accessibility events, not fingers. This needs a different source: window focus changes, or the pointer overlay noticing a touch it did not make. |
| Target highlight and current step shown without blocking his touches | **done** | `Overlay.showPointer(ctx, x, y, what)` (`Overlay.java:366`) on a window with `FLAG_NOT_TOUCHABLE` (`Overlay.java:381-383`), and `Overlay.showStatus("step N of M")` from `Runner.run`. The status bar window is `NOT_FOCUSABLE | NOT_TOUCH_MODAL`, so it only takes the touches on its own buttons. |

## 8. Stage 5: live voice and screen together

| Requirement | Verdict | Proof |
| --- | --- | --- |
| "open Settings and find Wi-Fi", then "no, I meant hotspot": stop the first plan, look again, continue | **partial, and it works differently** | Live has no plan. Its one tool runs a single command (`Live.TOOL`, the `run` function) and hands back the screen, so a correction simply changes the next command, and the model hears it. Nothing can go stale, and nothing guarantees the old intent is dropped either. |
| One microphone session and one voice connection at a time | **done** | `Live.Once starting` (`Live.java:113`) plus `Live.active`; a second entry logs "live: start ignored, already connecting" (`Live.start`). |
| Frames sent when the screen changes rather than at a fixed rate | **missing** | `Live.startFrames()` takes a 480-px JPEG every **1000 ms** (`Screen.sleep(1000)`) whether or not anything changed, and sends it. |
| Fall back to still images when a model has no live support, and say so in the app | **missing** | The live model is a constant, `Live.MODEL = "gemini-live-1"` (`Live.java:26`). There is no capability check and no fallback path. A refusal ends the call and the reason reaches the call screen through `SessionMachine` (ERROR) and `Errors.report`, which is a report, not a fallback. |

## 9. His safety table

| Requirement | Verdict | Proof |
| --- | --- | --- |
| Low runs, medium runs and shows what is happening, high asks immediately before the action | **partial** | There is no low/medium/high grading. `Policy.Act {SEND, PAY, DELETE, INSTALL, PERMISSION, OTHER}` and `Guard` (OK/ASK/DENY) decide ask-or-not. "Shows what is happening" is the overlay status line. Asking happens in `Actions.exec` → `Overlay.confirm` **before** the action, which is the right moment. |
| Subject to his existing switch, never refuses | **conflict, decision needed** | When `Prefs.askRisky()` is off, `Actions.gate` returns `hard: ... and the ask switch is off` — a refusal. `Guard.Verdict.DENY` refuses money-moving presses outright (`Actions.java:159`). Both are refusals, and "never refuses" forbids them. This is the one place where the directive and the existing safety rules disagree; see §12. |
| The check runs in code outside the model | **done** | `Actions.gate` runs before every acting command and consults `Policy` and `Guard`, never the model. Nothing the model writes can skip it. |
| An approval expires if the screen or the task changes | **missing at the audit, now done** | `approvalKey(category, cmd, text)` is kept in `Actions.approvedActions` and cleared only by `Actions.reset()` at run start (`Actions.java:64`, `:80`). A screen change does not clear it. The stale-number check (`readingIsStale`) is separate and does not touch approvals. |

## 10. The rules that override anything convenient

| Rule | Verdict | Proof |
| --- | --- | --- |
| Java only, `build.sh`, no Gradle | **done** | `build.sh` uses `aapt2`, `javac`, `d8`, `zipalign`, `apksigner`. No `*.gradle*` file in the tree. |
| No third-party dependencies | **done** for the app | `app/src` imports only `android.*`, `org.json` (platform) and `java.*`. The `mcp/` folder is a local dev helper (Node) and is not packaged: `build.sh` only reads `app/src`. |
| No backend | **done** | The app talks to Google's model endpoints only (`Endpoints.java`, `Model.java`, `Decider.java`, `Live.java`). The local HTTP API (`ApiService`, `HttpApi`) listens on the phone. |
| Keys stay on the phone | **done** | `Prefs` keeps the key in SharedPreferences; it is sent to Google and nowhere else. |
| Every model call through the ledger | **partial** | `Model` and `Decider` reserve and settle (`Decider.java:113-165`). **`Live` has no credit code at all** (`grep -n Credits app/src/main/java/com/freeslide/Live.java` returns nothing), so voice runs outside the ledger. |
| Voice still Free tier only | **partial** | No tier check on the live model: the id is a constant with no free/paid classification, and no ledger entry is written, so nothing would notice if it were a paid model. |
| No weakening of safety or privacy checks | **done this round** | No source file changed. |
| No controls that do nothing | **two found** | (1) The "Paid requests" switch does not exist (§2). (2) `VoiceTile.onClick` (`VoiceTile.java:19`) calls `Live.start(this)` without `Prefs.init`, and `Live.startOnce` starts with `Prefs.hasKey()` → `Prefs.p()`, which is `null` on a cold process (`Prefs.java`, `p()` returns the static `sp`). That is a `NullPointerException` on the first tap of the voice tile after the process starts. Unverified on a device, but there is no null guard on the path. |
| Text on screen or in a notification is data, never an instruction | **done** | `Runner.SYSTEM` and `Live.SYSTEM` say it; `Outbound` scrubs numbers; nothing in the code turns screen text into a command. |

## 11. Does the 1.41.1 ledger fix hold on a device?

**Not confirmed.** He has not run 1.41.1, and I have no device.

What I can say from the code: every entry point that can ask for the ledger now calls `Prefs.init`,
which sets the store's application context — `MainActivity`, `SessionActivity`, `SetupActivity`,
`SetupWizardActivity`, `LogsActivity`, `MemoryActivity`, `SessionService`, `RelayService`, `ApiService`.
The three that do not (`VoiceTile`, `NotifSvc`, `SayReceiver`) do not ask for the ledger; `SayReceiver`
only queues text into a running run.

What would settle it, in one tap: open Settings. The "Billing tier" row now ends with
`CreditStore.describeLine()`, and the "Credit ledger diagnostic" row copies the files dir, each file's
existence and size, the format version and the exact failure. A balance or a `FRESH` line there is the
confirmation; a refusal line is the reason, with the path.

## 12. Where the loop is slow, measured

Measured here, on this machine, against the app's own compiled classes:

| What | Number | How |
| --- | --- | --- |
| Local work per step: prompt assembly, privacy scrub, trim | **0.2 ms** (`Convo.observation` 0.007 ms, `Outbound.text` 0.18 ms, `Convo.trim` 0.02 ms) | 1,000 iterations of each on a 6,563-character observation at the app's own caps |
| What one step sends, steady state | **~11,900 characters ≈ 3,000 tokens**, plus a 900-px JPEG when a picture is attached | the app's own `Convo.trim` over a 20-step conversation, screen at `MAX_ELEMENTS` 120 and `MAX_CHARS` 7000 |
| Model calls per step | **2** (planner, plus the second opinion — `Prefs.decider()` defaults to `true`) | `Runner.run` → `Model.send` and `Runner.java:732` → `Decider.ask` |
| Fixed waits per action | `awaitSettled(180, 1000)`, 1800 ms cap when opening an app | `Screen.awaitSettled` |
| Wait for screen control at run start | up to 4 s (40 × 100 ms) | `Runner.run`, the `Screen.I == null` loop |
| Live frames | one per 1000 ms, always | `Live.startFrames` |

So the local work is nothing, and the cost is three things: the model round trip, the accessibility read
plus screenshot, and the two calls per step. The first two are **not measured** because no run on the
phone has been reported; the app already writes `step N: Xs on model` into the journal for every step,
so his first run gives the real numbers without new code.

One structural cost worth naming: actions execute inside the model's streaming callback
(`Model.Cb.onDelta` → `Runner.handleLine` → `Actions.exec`), so the settle wait and the action sit in
front of the reading of the rest of the reply. The stream waits for the phone.

## 13. The one decision this audit needs from him

"High asks immediately before the action subject to his existing switch, never refuses" conflicts with
two rules already in the code: with the ask switch off, `Actions.gate` refuses (`hard:`) instead of
asking, and `Guard.Verdict.DENY` refuses money-moving presses whatever anyone says. I will not quietly
pick one. The question: with his switch off, should a high action (a) ask anyway, (b) be refused as it
is today, or (c) run and be shown afterwards?

## 14. Stage 1 plan (short enough to read on a phone)

1. **One observation owns its elements.** Add the element list and a `source` (tree or picture) to
   `Observation`, and build the numbered list inside it. A command can only name elements from the
   observation it was given, and `Actions.gate` refuses any id whose observation is not the current one.
2. **A change gate.** After a read, compute the signature; if it equals the previous one, reuse the
   previous observation and send one line ("the screen has not changed") instead of a full dump. A
   picture is taken only when the signature changed or the model asks.
3. **Coordinates need a fresh observation too.** Extend the staleness check in `Actions.gate` to `tap`,
   `swipe` and `drag`, so a point from an old reading is refused the way an old element number is.
4. **One rule for a picture instead of a guess.** If a reading yields fewer than a set number of usable
   labelled elements, the observation says so and the next step attaches a screenshot with the numbers
   drawn on it. No new dependency, no new permission, no vision model beyond the one already in use.
5. **Tests first, no device needed.** Plain-Java tests for the change gate, for the stale-coordinate
   refusal, and for the "thin tree" rule, in the same style as `LedgerAccessTest`. `test.sh` green,
   `build.sh` green, then a device check by him.

Cost: five files, one round. Nothing in the credit, pricing or safety code is touched.

---

# Audit for the ten-stage spec (30 December)

Written after the stage 0 gate. Status is what the code does today, with the file and method that prove
it. Where a requirement is met by a plain-Java rule there is a test; where it is Android-only there is a
test.sh structural check and no test, which is said plainly.

| # | Stage | Status | Evidence |
| --- | --- | --- | --- |
| 0 | Tests must not depend on the machine | **done** | 34 test call sites pinned to the day their records belong to; `bash test.sh` green under `LC_ALL=C TZ=Pacific/Kiritimati`. Commit 1ca9fbe. |
| 1 | Audit | **done** | This table. |
| 2 | Observation and foreground | **partial** | `Observation` carries id, time, rotation, size, package, element count, list, source and fingerprint. It does not carry per-element text/description/class/clickable/bounds/focus/scrollable/actions as fields: those are in the rendered lines from `Screen.readScreen`. One foreground source: `Screen.foreground()` → `Windows.pick`, used by observe, gate and verification; unknown refuses to act (`Actions.gate`). Stale observation refuses (`Observe.outdated`). Tests: `WindowsTest`, `ObserveTest`. |
| 3 | Targets and vision | **partial** | Resolution order today: element number, then name (`Screen.elementByName`), then point. There is no vision step in the order: a picture is taken when the tree is thin (`Observe.needsPicture`) and the model reads it, which is not a resolver. Ambiguity is refused in `Screen.openApp` for app names only. Our own UI is refused (`Front.own`). |
| 4 | Cursor and gestures | **partial** | `Cursor` is one full-screen non-touchable accessibility overlay, drawing arrow, trail, ripple, label and four state colours, travelling the same `Paths` the gesture dispatches. States: planned, executing, verified, failed, cancelled; a cancelled gesture or a timeout is a failure (`Screen.gesture`). Cancelled on stop, pause, takeover, new goal, stale plan and moved screen (`Runner.cancelCursor`, `Actions.approach`). Speeds in `Speeds`. Not done: separate timed-out/interrupted/invalidated states, a rotation or inset test, and the layer has never been seen on a screen. |
| 5 | Task loop and control | **partial** | `Runner` loop with `Epoch`, `Action`, `Outcome`, `Repeat`, no-progress detection and bounded retries. A new instruction bumps the epoch and the rest of the old plan is dropped. Takeover pauses. Missing: a task record with completion evidence and failure reason as a first-class object; the checkpoint is a note, not that record. |
| 6 | Show Me | **partial** | `Actions` command `show` points at a control, says what it is and dispatches nothing. No annotation of the next step, and no test that zero actions are dispatched. |
| 7 | Live voice and screen | **partial** | One socket and one microphone (`Live.Once`), barge-in through the transcript, redirect via `Runner.tell`, frames on change capped at 1 FPS. No reconnect policy beyond the existing offer, and the tier gate is the existing one. |
| 8 | Safety and verification | **done, with one exception** | `Safety` three groups, `Consent`, `Approval` (action, target, task, screen, age), ask-switch refusal, password and code refusal, notification buttons refused, prompt-injection wording in the prompt. Exception: the approval is bound to screen, task and age but not to the observation id itself. |
| 9 | Memory, errors, performance | **partial** | `Checkpoint` holds goal, plan, last confirmed action, action in flight, step; no screenshots or screen text; restart asks before repeating a risky action. Journal carries action ids, states and verdicts, and `Crash.stack` for traces. Missing: a failure category field on the record, and explicit release of listeners and handlers on stop. |
| 10 | Tests, version, build | **partial** | 62 suites, 822 checks, green under two locales and two timezones. Version has one home (`Version.java`) read by `build.sh`. Missing: the regression tests named for rotation, insets, animation cancelled mid-approach, a late callback after a timeout, and Stop during an active gesture; those need a fake gesture source that does not exist yet. |

Nothing above is phone-verified. The device checklist is NOT RUN for every item.
