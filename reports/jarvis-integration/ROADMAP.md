# FreeSlide roadmap, P0 to P7

One roadmap for four specs, in the owner's phase order. The navigation bug is P0 and nothing below it starts until P0
passes on Duzz with his own test: from the chat screen, say go home, reach Android home, three times, then Settings,
Chrome, home, back, and still control the phone afterwards.

Where two specs describe the same thing, the later and more specific one wins, and every item names the spec it came
from so nothing is silently dropped:

- **S1** the master execution prompt (audit, Jarvis research, gap analysis, implementation, QA, the six files under
  `reports/release-audit/`).
- **S2** the hybrid screen perception engine (accessibility plus screenshot vision plus OCR, fusion, coverage, a debug
  view, five files under `reports/jarvis-integration/`).
- **S3** real-time screen sharing (preview, start/pause/resume/stop, modes read from the system, one file).
- **S4** the Jarvis integration programme (full audit of the Jarvis source, Android adaptation, thirteen files).

A document for a phase that has not started says so in its first line. Nothing here is written as a template that
describes nothing.

| Phase | What it is | Spec | State |
| --- | --- | --- | --- |
| P0 | Navigation out of our own screen, and the phone's own navigation from anywhere | S1 | code in `1.44.60`, NOT TESTED on a device |
| P0 | Live voice survives a dropped connection | S1 | code in `1.44.61`, NOT TESTED on a device |
| P0 | The log can be read in full, so a run can be verified | S1 | code in `1.44.61`, NOT TESTED on a device |
| P0 | A pending Android system dialog is named instead of stalling silently | S1 | not started |
| P1 | Screen reading that walks every window and keeps the top and bottom band | S1 | code in `1.44.55`, NOT TESTED on a device |
| P1 | The cursor draws every action | S1 | code in `1.44.58`, NOT TESTED on a device |
| P1 | Search: the grounded walk, and a write-up that does not come back empty | S1 | walk in `1.44.59`; the write-up has a journal line, cause not yet proven |
| P2 | Perception engine: one pipeline over the accessibility walk, the fingerprint and the diff, with OCR as a pluggable source | S2 | audit not started |
| P2 | ML Kit on-device OCR, Arabic and English, integrated into `build.sh` without Gradle | S2, approved by the owner 1 Jan | not started |
| P2 | Screen-understanding debug view | S2 | not started |
| P3 | Voice: wake word, VAD, on-device speech and TTS | S4 | NOT STARTED, gated on a cost, battery and testability estimate |
| P4 | Screen sharing: preview, start/pause/resume/stop, the mode the system granted | S3 | not started |
| P5 | Jarvis capability port: approval channel, phrase guard, rolling memory, workspace and plan management | S4 | partly done (approvals, memory, checkpoint) |
| P6 | Model and provider architecture, local providers, offline behaviour | S4 | not started |
| P7 | Extensibility, integrations, settings, documentation | S4 | not started |

## What is already ahead of the reference

Kept from the first Jarvis comparison, with its evidence in `FREESLIDE_MASTER_ENGINEERING_REPORT.md` section 8:
FreeSlide withholds a frame when the screen holds a sensitive number and skips unchanged frames by fingerprint, both of
which Jarvis does not do. Jarvis's phrase guard against claiming a click that did not happen is deliberately not ported:
FreeSlide decides from the screen after the action, which is stronger than reading the model's words.

## The rule this roadmap is judged by

The owner's sentence: he wants FreeSlide to control the phone reliably, not to describe why it cannot. Every phase below
P0 is worth nothing until P0 passes on a device, which is why P0 is the only row being worked on now.
