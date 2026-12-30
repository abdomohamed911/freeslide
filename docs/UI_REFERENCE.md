# What the reference clips show, and what FreeSlide takes from them

Source: `github.com/21ar/open-ui`, sparse clone, guides and the ChatGPT clip folders. I read `AI.md`,
then `guides/references/2174627008/DESIGN.md` (the ChatGPT app guide), then the `DESIGN.md` of each clip,
then pulled frames from each `video.mp4` with ffmpeg at 4 fps and looked at them. The strips below are
what I actually saw; the sampled times are frame positions (first, a third, two thirds, last), not
measured animation curves. The recordings are behaviour references: every shape FreeSlide draws is
drawn from scratch, and no OpenAI logo, mascot, name, sound or image goes into the app.

Clips inspected: 1369893032, 1334528278, 1182766116, 1226705455, 1784350657, 1212481100, 1874926392,
1779835124, 1729999327. Skipped on his instruction: Year cards, the flip, the scribble, the Santa voice,
the export fill.

---

## 1369893032 · 0052-chatgpt-listening · 10.82 s

**Observed.** Resting state is an ordinary light chat screen with a small dot in the middle of the empty
area. A tap on the voice icon takes the whole screen dark. In the dark state a large pale circle sits
centred, a one-word caption ("Connecting") sits under it, a small pause control sits bottom left, a red
circular close sits bottom right, and a small white waveform sits bottom centre. Later in the clip the
circle becomes a cloud-shaped blob with "Tap to interrupt" and four short vertical bars, then returns to
a solid circle with the bars and a listening caption. The transition between those shapes is a morph,
not a cut.

**Chosen for FreeSlide.** The same anatomy, drawn originally: orb centred, state caption under it, pause
56 dp bottom left, level bars bottom centre, red close 56 dp bottom right. Our `SessionMachine.State`
decides the shape, and the shape changes only when the state does. We do not copy the "Connecting"
word: our caption is the state's own name, and the ring is our own gradient.

## 1334528278 · 2039-chatgpt-voice-blob-gradient-interaction · 7.83 s

**Observed.** A light chat screen, then a blue-to-violet gradient sphere appears roughly mid-screen and
drifts down as the conversation fills, staying soft-edged and lit from the top left.

**Chosen for FreeSlide.** The READY and LISTENING orb is a gradient ball drawn on one Canvas view, with
our accent (`#4DA3FF` dark, `#0A6CDB` light) as the lit side. No bitmap, no shader downloaded.

## 1182766116 · 2200-chatgpt-new-chat-drag-up-gesture-animation · 5.73 s

**Observed.** The chat sits at rest with an input pill, a mic and a blue send. Pulling up from the bottom
brings a small blue circle with a pencil glyph and the label "New chat"; a ring appears around it as the
pull continues; releasing early lets everything settle back with nothing happening. The gesture only
begins when the list is already at the bottom.

**Chosen for FreeSlide.** A 36 dp ring that draws clockwise with the pull distance, the label "New chat"
beside it, a snap to a filled accent circle with a pencil at the 96 dp threshold, one light haptic at the
threshold, and a full settle back below it. Disabled while a task runs; the top bar and drawer still
start a new chat. The threshold arithmetic lives in a plain Java class with tests.

## 1226705455 · 2053-chatgpt-model-intensity-slider-interaction · 11.67 s

**Observed.** A dark chat with the keyboard up. A sheet rises over the keyboard showing a value label
("5.6 High") and a horizontal slider with an oversized thumb; the sheet goes back down and the chat
returns. The keyboard stays up throughout.

**Chosen for FreeSlide.** A bottom sheet that lists only the models actually configured, with eligibility
from the existing rules, and no invented intensity number. Choosing keeps the existing consent and
billing flow untouched.

## 1784350657 · 1977-chatgpt-intelligence-picker-long-press-slider-interaction · 4.82 s

**Observed.** A dark sheet titled "Intelligence" with three stacked rows, each with a small bar glyph and
a radio dot on the right. The selected row expands to show its name ("Extended") with a check; the others
stay collapsed.

**Chosen for FreeSlide.** The same vertical, three-stop idea for action speed, driven by the real values in
`Speeds` (Deliberate 500, Balanced 220, Fast 80 ms): the drag stretches the thumb, it snaps on release with
a haptic per stop, a cancelled drag restores the old value, and a radio-button alternative exists for
TalkBack. The caption says "Changes pointer animation only."

## 1212481100 · 0600-chatgpt-choose-voice-swipe-interaction · 33.0 s

**Observed.** A dark screen titled "Choose a voice": a blue gradient orb centred, the voice name under it
("Spruce", "Juniper", "Sol" across the clip), a dot indicator row under the name, and a white pill at the
bottom ("Set as default"). Swiping moves orb, name and description together; the dots follow the drag.

**Chosen for FreeSlide.** Only if Google's own documentation confirms the current Live model accepts a
voice name: a horizontal pager with the orb, the name, one line of description from that documentation,
dots, and previous and next buttons. Dragging previews; releasing past 40% of the width, or a fling,
commits; otherwise it restores. Only the committed value is saved, and it is sent in the Live setup.
No preview audio unless it costs nothing and needs no consent.

## 1874926392 · 2064-chatgpt-plus-get-started-value-prop-story-interaction · 5.33 s

**Observed.** A light screen with a pastel illustration filling the top half and a white card below it
holding a title, two short lines of body text and a dark pill button at the bottom. Several panels follow
in the same shape.

**Chosen for FreeSlide.** Up to four short slides before the real permission and key steps: you talk to it,
it reads your screen, you watch it and can stop it, approvals and privacy. Next, Back, Skip and a progress
bar; the privacy and data-use notice is not skippable if the current flow requires it.

## 1779835124 · 2193 light · 11.58 s and 1729999327 · 2192 dark · 7.87 s

**Observed.** Light: a chat screen with a friendly greeting, then a blue gradient screen holding a white
3D dot with two black eyes, the title "Meet your dot", body text and a Continue button, with a
"Customize your dot" pill above it. Dark: the same composition on navy. The dot floats gently.

**Chosen for FreeSlide.** Our orb, which is a circle and not a mascot with eyes, floats gently on the
first-run onboarding only. Under reduced motion there is no float at all.

---

## What is observed and what is chosen

Observed: shapes, order of states, which control sits where, what a gesture does when released early or
late, and that the reference keyboard stays up under its sheet.

Chosen: every colour (from FreeSlide's own tokens), every duration (from the motion table in the tokens
section, not from the clips), the type sizes, the wording, the haptic, the threshold distances, and which
reference features FreeSlide leaves out because its engine has nothing behind them.
