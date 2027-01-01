# FreeSlide bug tracker

Every entry carries its evidence and its state. A bug is only closed when a build with the fix has been seen working
on a device, or when the row it came from has been explicitly withdrawn.

Severity: critical (the owner cannot use the app as promised), high (a feature gives a wrong or missing result),
medium (a rough edge), low (cosmetic).

| # | Severity | Bug | Evidence | State |
| --- | --- | --- | --- | --- |
| B18 | critical | Live voice ends the moment another app comes to the front: the call tears down with a NullPointerException and the floating bar comes back | DUZZ DEVICE TEST FAILED 1 Jan, 1.44.55. Journal verbatim: "live: the resume failed: NullPointerException: Attempt to invoke virtual method 'boolean com.freeslide.Ws.send(java.lang.String)' on a null object reference at com.freeslide.Live.openSocket(Live.java:282)", then "call: ERROR -> ENDED (Call ended.)", then "overlay: the call closed, so the floating bar is back" | fixed in 1.44.57 (`Sockets.current` gate, and a failed resume no longer ends the call), NOT TESTED since |
| B1 | critical | The cursor draws no pointer for scroll, type, enter or open; the owner's own frame shows "scroll down" with nothing on screen | OWNER DEVICE, 1 Jan frame. `Actions.pointsFor` returns a path for tap, swipe, drag, press and long only | open |
| B2 | high | The grounded search endpoint answers 404 on the hardcoded model and the verdict latches for the session, so every answer says "live Google search unavailable" | DUZZ DEVICE TEST FAILED 1 Jan, 1.44.55: "grounded: the search endpoint answered 404, so live Google search is off from now on" | fixed in 1.44.56 (`249e167`), NOT TESTED since |
| B3 | high | The notification answer drops items the payload contains and drops the Do Not Disturb line | DUZZ DEVICE TEST FAILED 1 Jan, 1.44.55: payload 5 lines, answer named 4 while saying five | prompt rule in 1.44.56, NOT TESTED since |
| B4 | high | A running timer's notification is read as "(no words in it)" | DUZZ 1 Jan, 1.44.55 payload line: "2. Clock  (no words in it)" | open; held for the next payload line |
| B5 | high | The Settings page shows no version string | DUZZ DEVICE TEST FAILED 1 Jan, 1.44.55 | fixed in 1.44.56 (`249e167`, line moved inside `build()`), NOT TESTED since |
| B6 | high | The second opinion never ran on a fresh balance, so runs carried on unverified | journal: "no credits are left for a second opinion"; `Decider` forced `Math.max(1L, cost)` | fixed in 1.44.55 (`ed9d383`), NOT TESTED since |
| B7 | high | The chat answer waited for Stop before drawing | DUZZ 1 Jan: PASS after fix | fixed in 1.44.55 (`42567fb`), DUZZ DEVICE TEST PASSED 1 Jan |
| B8 | high | The log page does not scroll past the first screenful | DUZZ 1 Jan, 1.44.54 | open; which view was dragged is unknown, so no fix is attempted on a guess |
| B9 | high | Top and bottom controls of a screen were invisible and unpressable (YouTube search icon, tab strip, bottom navigation) | OWNER DEVICE frame; cause read in `Screen.readScreen` | fixed in 1.44.55 (`c5ce5f7`), NOT TESTED since |
| B10 | medium | The app's own live search line says "unavailable" inside answers even when a web fallback answered | DUZZ 1 Jan, 1.44.55 | same cause as B2; follows B2's retest |
| B11 | medium | A run reported DONE and UNCERTAIN at the same time | DUZZ 1 Jan, 1.44.49: "done ... -> UNCERTAIN: DONE" | fixed in 1.44.50 (`Outcome.classify`), DUZZ DEVICE TEST PASSED 1 Jan |
| B12 | medium | A finished card kept PAUSE and STOP | DUZZ 1 Jan, 1.44.49 | fixed in 1.44.50, DUZZ DEVICE TEST PASSED 1 Jan |
| B13 | medium | A card came back after a kill as a live run with a dead STOP | DUZZ 31 Dec, 1.44.42 | fixed in 1.44.43/1.44.44, DUZZ DEVICE TEST PASSED 1 Jan |
| B14 | medium | The app crashed on every resume after a mid-run kill | device log: IllegalStateException, child already has a parent | fixed in 1.44.44 (`4ce03fb`), DUZZ DEVICE TEST PASSED 1 Jan |
| B15 | medium | The Clock keypad put a duration in the seconds column (7 minutes became 7 seconds; 700 after a leftover 07 gave 77 minutes) | DUZZ 1 Jan, 1.44.45 and a hand test | fixed by the system timer path in 1.44.48, DUZZ DEVICE TEST PASSED 1 Jan |
| B16 | low | The stop bubble began with a lowercase "you" | DUZZ 1 Jan, 1.44.44 | fixed in 1.44.45 |
| B19 | low | The drawer would not open again for the rest of the session after a stopped run, so the log section was unreachable | DUZZ 1 Jan, 1.44.55, one occurrence, no cause known | open, not chased until it repeats |
| B17 | low | OPEN THE SWITCH opened the accessibility list rather than the service page | DUZZ 1 Jan: the platform refuses the detail page without the signature permission OPEN_ACCESSIBILITY_DETAILS_SETTINGS | not a bug: the list is the only possible route. The wizard wording now says so (1.44.53) |

## Totals

- Open: 4 (B1, B4, B8, B19).
- Fixed and device-verified: 7 (B7, B11, B12, B13, B14, B15, B16).
- Fixed and awaiting a device retest: 6 (B2, B3, B5, B6, B9, B18).
- Withdrawn as not a bug: 1 (B17).
