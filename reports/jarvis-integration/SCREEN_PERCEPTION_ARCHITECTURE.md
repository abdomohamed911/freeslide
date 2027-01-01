# Screen perception architecture

**Phase P2 has not started.** This document is the design that the phase will build against. No perception code exists in
the app today beyond what is named under "what already exists" below, and nothing here is a claim about a device.

## The rule that shapes it

One observation pipeline. The app already has an accessibility walk, a fingerprint, a diff, a foreground decision and a
screenshot path. A second pipeline beside them is how the two-reader class of bug happened, so the perception engine is an
extension of `Screen`, not a neighbour of it.

## What already exists, and is reused

| Piece | Where | What it gives |
| --- | --- | --- |
| The accessibility walk | `Screen.readScreen` | numbered elements with text, class, bounds, clickable and editable state |
| Window enumeration | `Screen.where`, `Screen.collectWindows`, `Windows` | which window is in front, and every window the phone reports |
| Window events | `Screen.onAccessibilityEvent`, `Screen.noteWindow` | a window appearing, read at the moment it appears |
| The fingerprint | `Screen.currentFingerprint` | "the screen did not change" without a picture |
| The diff | `Screen.diff` | what changed between two reads |
| The screenshot | `Screen.screenshotJpeg` | the screen as a picture, with numbered boxes drawn on it, five-second bound |
| The sensitivity gate | `Outbound`, `Sensitive`, `Gate.maySendScreen` | what may leave the phone, and what never may |
| Coordinates | `Paths`, `Places` | one decision for the cursor and the gesture |
| The state | `AgentState` | one authoritative state for the run and the call |

## The pipeline

1. **Capture.** Accessibility walk first, screenshot only when the walk is thin or the question is visual. Both are
   timestamped, and both carry the observation generation (`Epoch`) so a stale observation cannot be acted on.
2. **Sources.** Each source returns elements in one shape: `Source` (ACCESSIBILITY, VISION, OCR), a rectangle, text, and a
   confidence. Accessibility is authoritative for text and bounds; OCR is authoritative for text that the tree does not
   expose; vision is authoritative for the existence and position of something with no text.
3. **Fusion.** Match by rectangle overlap and text equality, keep the highest-confidence text, keep every source on the
   element (`sources` list), and mark an element unresolved when the sources disagree on bounds by more than a fifth of
   its area. Duplicates collapse; provenance never does.
4. **Coverage.** Every observation reports, as counts: elements found, elements with text, elements only OCR saw, elements
   only the tree saw, unresolved regions, and the share of the screen covered by any element. An observation is PARTIAL
   when the screenshot failed, when OCR did not run, or when the walk was truncated. There is no "complete" claim.
5. **Coordinates.** The spec's normalised 0 to 1000 space is computed from the pixel space at the edge, in one function,
   and `Paths` remains the only place pixels become a gesture.
6. **Confidence and gating.** A target below the confidence floor is not pressed: the run is told what was ambiguous and
   what it can do about it (read again, scroll, or ask). The floor is a constant in one place, and a test asserts that a
   low-confidence target cannot reach the dispatcher.
7. **Diff classes.** A change is classified as none, content, layout, overlay, or screen, from the fingerprint and the
   element diff, so "the tap did nothing" and "the screen changed underneath" are different facts.
8. **The debug view.** A screen that shows the last observation as the pipeline saw it: the picture with numbered boxes,
   the element list with each element's sources and confidence, the coverage counts, and the reason for the state. It is
   built as soon as fusion exists, because it is what turns "it did not see the button" into a picture.

## OCR as a pluggable source

The owner approved Google ML Kit on-device text recognition for Arabic and English on 1 January 2027. The engine takes an
`Ocr` interface with one method: an image in, text regions with boxes out. The ML Kit implementation is one file behind
that interface, the bundled Latin and Arabic models are preferred over the Play Services download so a first read never
waits on a download inside a task, and the interface exists so the engine can be tested with a stub and so a different
recogniser is a file, not a rewrite. Nothing in the engine imports ML Kit.

The dependency itself has to go into `build.sh`, not Gradle: the AARs are fetched at build time, `classes.jar` is
extracted from each, any manifest entries are merged into the app's, and the exact artifact list goes into the commit
message so the build stays reproducible.

## What this does not promise

It does not promise that every control is seen. It promises that what was seen, what was not, and what was guessed are
counted and shown, and that a target is only acted on when the pipeline is sure enough to say so.
