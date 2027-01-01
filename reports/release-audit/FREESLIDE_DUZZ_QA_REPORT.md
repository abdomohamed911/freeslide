# FreeSlide Duzz QA report

Device verdicts are the tester's, relayed through the coordinating agent. Nothing in this file is filled in from
the source, and a row with no round behind it is NOT TESTED rather than passed.

**Counts, as of 1 January 11:43 (build 1.44.55 unless stated):**

| Verdict | Count |
| --- | --- |
| DUZZ DEVICE TEST PASSED | 8 |
| DUZZ DEVICE TEST FAILED | 4 |
| INCONCLUSIVE (no evidence either way) | 2 |
| PARTIAL (part seen working, part seen failing) | 1 |
| NOT TESTED | 24 |
| BLOCKED on Duzz | 3 |

## Baseline device record (relayed by the coordinating agent)

Pixel 6a, Android 16, 1080x2400 portrait, package `com.freeslide`, build 1.44.55 (122), APK hash matching the
published asset, accessibility service on, notification access on, the overlay drawn over Clock and YouTube, the
battery-optimisation dialog answered Allow. Density and network state were not recorded; the tester will add them.

The pass, fail, partial and blocked numbers add up to the rows actually run; the NOT TESTED count is the matrix rows
with no round behind them, and it is the honest measure of how much of this system has not been seen working.

## Passed

| Row | Build | Evidence |
| --- | --- | --- |
| Timer task, system Clock path | 1.44.49 | "timer: asked the system Clock for 7 minutes"; Clock came up on its own, dial at 7 minutes counting from 06:50; "7 minute timer running", Result: done, 1 step, 12 s |
| Kill and recovery, RESUME then STOP | 1.44.44 | INTERRUPTED card at a 10 s kill with the in-flight press named; STOP ended it at once; "You stopped it, so nothing else ran." |
| Live voice opens a session | 1.44.49 | "live: ready", session open on gemini-live-1, call screen LISTENING |
| Chat answer no longer hangs | 1.44.55 | "Checking dates" cleared at 26 s with no Stop; answer drew at 28 s with a source line |
| Chat storage: new, rename, delete, survive a kill | 1.44.42 | all four parts, both chats present after a force stop |
| Wizard screen-control step | 1.44.45 | landed on the accessibility list with the step flipping to "It can see the screen" once granted |
| Wizard key landing and Save above the keyboard | 1.44.52 | "settings: the page moved so Save is above the keyboard"; key saved with the keyboard up |
| Drawer from a sideways swipe in the chat | 1.44.43 | drawer opened with the chat list under a Clock notification |

## Failed

| Row | Build | What was seen |
| --- | --- | --- |
| Settings version string | 1.44.55 | no version anywhere on the page; the journal's first line was correct |
| Notification answer | 1.44.55 | payload 5 lines including the DND sentence; answer named four things while saying five, and never mentioned DND |
| Live voice with another app in front | 1.44.55 | YouTube started, live call started, YouTube brought forward: the call ended at once. Journal: NPE on `Ws.send` at `Live.openSocket(Live.java:282)`, then "call: ERROR -> ENDED", then the floating bar came back. The setup itself was right (models/gemini-live-1, AUDIO, en-US, full command set) |
| Live Google search | 1.44.55 | "grounded: the search endpoint answered 404, so live Google search is off from now on", then a web fallback |

## Inconclusive

| Row | Build | What was seen |
| --- | --- | --- |
| Timer task "start a 5 minute timer" | 1.44.55 | 1 action in 8 m 44 s, a mid-run model switch ("gemini-3.6-flash could not take the step"), stopped at step 3 of 30 with the Clock's own "Time's up" dialog in front. The dialog suggests the timer did fire, so this may be a verification failure rather than an action failure. The journal decides it; not settled at the time of this report |
| Second opinion on a fresh balance | 1.44.55 | no second-opinion line captured either way, because the drawer stopped opening. Not a pass |

## Partial

| Row | Build | What was seen |
| --- | --- | --- |
| Notification reader | 1.44.55 | the payload is now right (DND line, five numbered items, the app's own notice), the write-up is not |

## Blocked on Duzz, with the reason

| Row | Reason |
| --- | --- |
| Microphone audio in live voice | the Duzz phone has no microphone |
| Landscape and rotation | no rotation control on the Duzz phone |
| Control API over HTTP | no reachable address or tunnel from Duzz |

## State integrity

The owner's standard: a screenshot showing the right label is not enough; the underlying state, the dispatcher and every
visible status surface must agree. This section's rows count in the totals above.

| Row | Build | Verdict | Evidence |
| --- | --- | --- | --- |
| A permission dialog moves the run to waiting | 1.44.66 | NOT TESTED | source: `Screen.noteWindow` (on `TYPE_WINDOW_STATE_CHANGED`) + `Permission.fromWindow` + the waiting transition in `Runner.observation` |
| The dispatcher refuses while waiting | 1.44.65 | NOT TESTED | source: `Actions.check` → `AgentState.mayDispatch(Journal.agent)`; `StateIntegrityTest` |
| A run is not complete without a fresh look and a verified outcome | 1.44.65 | NOT TESTED | source: `AgentState.mayComplete`; `StateIntegrityTest` |
| A replaced live session's callback cannot change state | 1.44.65 | NOT TESTED | source: `AgentState.callbackApplies`, `Sockets.current`; `StateIntegrityTest` |
| The log can be read in full on a device | 1.44.66 | NOT TESTED | source: `Journal.page`/`pages`, Older/Newer in `LogsActivity`; the export journals the MediaStore URI |
| Every surface shows one state | 1.44.68 | NOT TESTED | card, chat, foreground notice, finished notice and the call screen all read `AgentState.surface(Journal.agent, ...)`; `SurfaceLabelTest` checks the labels and the three surfaces |

Any mismatch found on a device is recorded here as a failure, not as a note.

## Not tested

Everything in the matrix with no round behind it: approvals for send, pay and delete; the cursor on any action; the
Quick Settings tile (which exists in the source and has no device result); memory lessons after a real task; Recap; the log page's
scrolling; light theme; font scale 2.0; 320 dp width; TalkBack; landscape; Android 15 and below; the overlay on a
real screen; the Control API; session resumption after a dropped call; the app on the owner's own phone beyond the
rows he reported himself.

The tester is working through the matrix now. This file is updated only from its reports, and each update carries the
build, the journal line and the timestamp.
