# FreeSlide Duzz QA report

Device verdicts are the tester's, relayed through the coordinating agent. Nothing in this file is filled in from
the source, and a row with no round behind it is NOT TESTED rather than passed.

**Counts, as of 1 January 11:43 (build 1.44.55 unless stated):**

| Verdict | Count |
| --- | --- |
| DUZZ DEVICE TEST PASSED | 8 |
| DUZZ DEVICE TEST FAILED | 3 |
| PARTIAL (part seen working, part seen failing) | 1 |
| NOT TESTED | 26 |
| BLOCKED on Duzz | 3 |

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
| Live Google search | 1.44.55 | "grounded: the search endpoint answered 404, so live Google search is off from now on", then a web fallback |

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

## Not tested

Everything in the matrix with no round behind it: approvals for send, pay and delete; the cursor on any action; the
Quick Settings tile (which does not exist in the source); memory lessons after a real task; Recap; the log page's
scrolling; light theme; font scale 2.0; 320 dp width; TalkBack; landscape; Android 15 and below; the overlay on a
real screen; the Control API; session resumption after a dropped call; the app on the owner's own phone beyond the
rows he reported himself.

The tester is working through the matrix now. This file is updated only from its reports, and each update carries the
build, the journal line and the timestamp.
