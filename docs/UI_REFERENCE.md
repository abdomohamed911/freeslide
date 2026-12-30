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

---

## The five clips that were skipped first, now inspected

His 9:51 PM addendum puts all fourteen recordings in scope, so these five were pulled, sampled at 4 fps
and looked at like the rest. The notes below are what the frames show.

### 1818151741 · 1836 · outro cards swipe · 6.40 s

**Observed.** A warm gradient page: a "Thanks for chatting this year" heading, a paragraph, three stat
lines, then a horizontal row of cards. Each card has a small title, one line of body and its own pill
button ("Start chatting"). Swiping moves the row; a card at the edge is partly off screen, so the next
one peeks. The row does not snap to a page in the frames; it slides.

**Chosen for FreeSlide.** The end of Recap: horizontal cards of real suggested actions (try a task,
start voice, use Show Me), each filling the input and never running it. Original artwork, our tokens,
and the peek kept so the row reads as scrollable.

### 1940858377 · 1753 · stats flip · 2.49 s

**Observed.** "Your 2025 chat stats" on the same gradient: round cream cards carrying numbers (14K,
502, 1,322, 16.1K, 1%, 0.1%, Oct 30) settle into a grid, each appearing with a scale and fade rather
than a hard cut. The clip is short, so the stagger is fast.

**Chosen for FreeSlide.** Six round cards, each with an original mark and one real number from this
phone's own history: runs, tasks done, tasks stopped, blocked actions, days used, credits spent. Fewer
cards when fewer numbers exist; an empty state when there are none; nothing invented.

### 1378157725 · 1752 · scribble reveal · 4.99 s

**Observed.** A frosted, misty layer over a card, with the line "What does 2025 hold for you? Wipe away
the mist of mystery and find out the message" underneath. Wiping with a finger clears the mist where it
passes and a message appears in coloured text.

**Chosen for FreeSlide.** The same idea on one real fact about this phone (for example the app the
agent has worked in most). The mist clears under the finger, and a Reveal button does the same thing for
anyone who cannot scribble, with the fact announced once.

### 1300099451 · 0905 · festive voice picker · 13.55 s

**Observed.** A white screen with a black circle in the middle that becomes four vertical black pills,
changing height as the voice sample plays. Under it: the voice's name ("Santa"), a one-line subtitle,
a row of dots, and a dark "Start new chat" button; Cancel sits at the top left the whole time.

**Chosen for FreeSlide.** Our picker already has the name, the description, the dots and a bottom
button. The intro shape is worth taking: our orb's four pills (the same shape the orb already draws
when the model speaks) as the resting state of the picker, with Cancel in the top left. No festive name,
voice or artwork goes in.

### 1406669000 · 0908 · export fill · 6.68 s

**Observed.** A "Share Clip" screen: Cancel top left, a card with the orb and "Made with ChatGPT", a
playback bar, and a Share button that becomes "Exporting…" with a progress fill running along it, then
the share sheet. The fill follows the export, not a fixed timer.

**Chosen for FreeSlide.** "Share recap" and "Share log" buttons whose label becomes "Exporting…" and
whose fill follows the real work of building the file, then the system share sheet, with a cancel and a
failure state. Sensitive data is scrubbed before the file is built: no goal text, no key, no message
content, only counts and outcomes.
