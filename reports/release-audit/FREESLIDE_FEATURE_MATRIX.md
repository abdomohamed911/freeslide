# Feature inventory

Read at commit `249e167` (1.44.56). Two columns matter and they are never merged: **in code** says the feature
exists and names the file and line; **on a phone** says what a round actually saw, with the build and the date. A
blank device column means no round has reported it, which is not a pass.

Device evidence comes from the Duzz rounds reported on 31 Dec and 1 Jan, and from the owner's own phone where
stated. Nothing here is filled in from the source.

## Answers and chat

| Feature | In code | On a phone | Note |
| --- | --- | --- | --- |
| Chat question answered by a model | `MainActivity.java` `think()` → `Model.triage` | PASS 1 Jan, 1.44.55: answer drew at 28 s with a source line | the "stuck on Checking dates" fault was fixed in 1.44.55 (`showAnswer` now clears the live bubble) |
| Facts block with the phone's notifications | `MainActivity.java:589` `NotifSvc.digest(6)` | HALF 1 Jan, 1.44.55: payload right, answer lost the DND line and one item | the write-up rule was added in 1.44.56, not yet retested |
| Live Google search (grounded) | `Grounded.java:356` `askStream` | FAIL 1 Jan, 1.44.55: endpoint answered 404 and latched off for the session | 1.44.56 walks three models and logs each status, not yet retested |
| Plain web search fallback | `Web.java:24` | PASS 1 Jan: "web search: 3 result(s)" | |
| Source line under an answer | `MainActivity.showAnswer` | PASS 1 Jan, 1.44.55 | |
| Chat storage: new, rename, delete, survives a kill | `Chats.java` | PASS 31 Dec, 1.44.42: all four parts | |
| Recap of past runs | `RecapActivity.java` | NOT RUN | |
| Memory lessons from a real task | `Lessons.java:31` | NOT RUN | |
| Second opinion on the fastest model | `Decider.java:24` | code fixed 1 Jan (1.44.55): the forced minimum credit refused free models; not yet retested | `SecondCost.java`, `SecondCostTest` |

## Phone control

| Feature | In code | On a phone | Note |
| --- | --- | --- | --- |
| Read the screen as a numbered list | `Screen.java:690` | PASS 1 Jan, 1.44.42: Clock's 5m chip listed as element 11 and pressed by number | band pass and multi-window read added in 1.44.55, not retested |
| Press, type, enter, scroll, open, keys | `Actions.java:34` | PASS 1 Jan, 1.44.48: the timer run pressed the Clock preset | |
| Self-observation guard | `Screen.ownInFront`, `Runner` front lines | PASS 1 Jan, 1.44.41: "front: Clock at step 1", never Freeslide | |
| Cursor pointer over the target | `Cursor.java:29` | FAIL by the owner's own frame (1 Jan): "scroll down" drew no pointer | the pointer is only drawn for tap, swipe, drag, press, long |
| Approvals for send, pay, delete, call, install | `Safety.java:27`, `Overlay.java:21` | NOT RUN for send, pay, delete; PASS for the Allow once path on 31 Dec | |
| Recovery after the app is killed | `CheckpointStore.java:60` | PASS 1 Jan, 1.44.44/1.44.49: INTERRUPTED card at a 10 s kill, RESUME then STOP worked | |
| STOP from any state | `MainActivity.drawTaskCard` stop handler | PASS 1 Jan, 1.44.44 | |
| A named timer, asked of the system | `ClockTimer.java`, `Timers.wanted` | PASS 1 Jan, 1.44.49: Clock came up on its own, 7 minutes on the dial, "7 minute timer running" | |
| A duration checked against the screen | `Timers.problem`, `Report.check` | not retested since 1.44.47 | the refusal has unit tests only |

## Voice

| Feature | In code | On a phone | Note |
| --- | --- | --- | --- |
| Live voice session opens | `Live.java:424`, `Ws.java` | PASS 1 Jan, 1.44.49 on Duzz: setup accepted, "live: ready", LISTENING | first time it ever opened |
| Microphone in and audio out | `Live.java` audio loop | NOT TESTABLE on Duzz (no microphone); the owner's phone only | |
| Barge-in | `BargeInTest`, `Live` activity handling | NOT RUN | |
| Voice fallback with still pictures | `VoiceFallback.java` | NOT RUN | |
| Session resumption handle | `Live.setup` sends `sessionResumption` | NOT RUN; `sessionResumptionUpdate` from the server is not read | a dropped call would not resume |

## Surfaces and plumbing

| Feature | In code | On a phone | Note |
| --- | --- | --- | --- |
| Notification reader | `NotifSvc.java:264` | HALF 1 Jan: payload right, answer compressed; the timer's own words still read as "(no words in it)" | |
| Control API over HTTP | `HttpApi.java:25` | NOT TESTABLE on Duzz (no reachable address); the owner's phone | |
| Quick Settings tile | `VoiceTile.java` (`extends TileService`), declared in `AndroidManifest.xml` with `BIND_QUICK_SETTINGS_TILE` and the `QS_TILE` intent filter; the Add button is `SetupActivity.java:416-425` calling `requestAddTileService` | NOT RUN | exists in source; no device result |
| First-run wizard | `SetupWizardActivity.java` | PASS 1 Jan, 1.44.45/1.44.52: screen-control step opens the accessibility list, key step lands on the key box, Save reachable with the keyboard up | |
| Drawer and chat list | `MainActivity.openDrawer` | PASS 1 Jan, 1.44.43: sideways swipe in the chat opens it | |
| Logs page | `LogsActivity.java` | FAIL 1 Jan, 1.44.54: the log does not scroll past the first screenful | which view was dragged is still unknown |
| Version visible | `SetupActivity.build` | FAIL 1 Jan on 1.44.55 (line added before the page was cleared); fixed in 1.44.56, not retested | |
| Landscape, light theme, large font | `Insets.java`, colours | NOT RUN | |
| Money ledger and credits | `Credits.java:278` | PASS in the sense that answers settle on the provider's reported tokens; the ledger has 60+ unit tests | |

## Gaps this inventory found in the source

1. ~~No Quick Settings tile anywhere in the code.~~ CORRECTED 1 Jan: the tile exists (`VoiceTile`, a `TileService`, declared in the manifest with the tile permission and intent filter, with the Add button at `SetupActivity.java:416-425`). The earlier finding came from a keyword search, not from reading the manifest, and it was wrong.
2. **`sessionResumptionUpdate` is never read**, so the resumption handle is sent but the answer is ignored.
3. **The cursor has no path for scroll, type, enter or open**: `Actions.pointsFor` returns a path for tap, swipe,
   drag, press and long only.
4. **A notification whose words live only in its layout can still come out as "(no words in it)"** on a real timer,
   so the RemoteViews read added in 1.44.53 is not reaching that case.
5. **The grounded search path is one model name with a session-long latch**, which is how a 404 became "live search
   is off" for the rest of a session.
6. **No device evidence at all** for: landscape, rotation, light theme, large font, the tile, the Control API, the
   overlay on a real screen, send/pay/delete approvals, microphone audio.

## How to read a row

- PASS means a round reported it working, with a journal line or a screenshot, on the build named.
- HALF means part of the row was seen working and part was seen failing, both named.
- FAIL means a round saw it fail, on the build named.
- NOT RUN means no round has reported it. It is never a pass, and it is never filled in from the source.
