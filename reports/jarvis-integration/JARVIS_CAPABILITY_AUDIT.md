# Jarvis capability audit

Source read: `github.com/Slim-Hady/Jarvis`, cloned at depth 1 on 1 January 2027, 54 Rust and TypeScript files, about
16,600 lines of Rust in `src-tauri/src`. Every line below is read from the source, not from the README. The comparison
conclusions in section 2 are the ones from the first pass and they survive this deeper read.

## 1. What Jarvis actually contains

| # | Capability | Where it lives | What it does, in its own terms | FreeSlide today | Verdict |
| --- | --- | --- | --- | --- | --- |
| 1 | Voice interaction | `live_voice.rs` (1,781 lines) | Gemini Live, bidirectional audio, tool calls, screen vision toggled mid-call | `Live.java`: same shape, plus frame withholding | parity, FreeSlide stricter on privacy |
| 2 | Wake word | `audio/wake_word.rs` (987), `audio/openwakeword.rs` (423) | Sherpa-ONNX keyword spotting and an OpenWakeWord ONNX model, both local | none | not portable yet: needs a native ONNX runtime and a model file |
| 3 | Speech to text | `audio/stt.rs` (1,449) | Silero VAD plus Moonshine Base int8, offline | phone's own recogniser for voice notes | not portable yet: same runtime problem |
| 4 | Voice activity detection | inside `stt.rs` | Silero VAD gates the recogniser | none (the phone's recogniser does its own) | not portable |
| 5 | Text to speech | `audio/tts.rs` (782), `audio/gemini_tts.rs` | local Piper, or Gemini TTS | Android TTS | covered by the platform |
| 6 | Live conversational interaction | `live_voice.rs` | one session, resumption handle, screen vision | `Live.java` | parity |
| 7 | Screen Eyes | `desktop/system_eyes.rs` (601) | a sub-25 ms telemetry loop over the OS window state | `Screen.readScreen` accessibility walk | different by platform, same purpose |
| 8 | Screenshot analysis | `computer_control.rs` (3,353) | captures, diffs and describes | accessibility screenshot plus an optional model picture | parity |
| 9 | OCR | none found as a separate component | text comes from the model's vision | none yet; ML Kit approved | FreeSlide ahead once OCR lands |
| 10 | Visual target identification | `computer_control.rs` | the model returns coordinates, the app clicks them | the accessibility tree first, coordinates second | FreeSlide stronger: named controls beat pixels |
| 11 | Coordinate interaction | `computer_control.rs` | yes | `Actions` tap/swipe/drag | parity |
| 12 | Browser automation | `cdp_browser.rs` (853), `browser_bridge.rs` (928) | Chrome DevTools Protocol over a loopback WebSocket | Android intents and the accessibility tree | not applicable to Android in this form |
| 13 | Agent planning | `agent.rs` (1,731) | a step loop capped at 15 steps | `Runner` with a step ceiling | parity |
| 14 | Task execution | `jobs.rs` (315) | a background job coordinator with a live step timeline | `SessionService`, `Runner`, `Journal` | parity |
| 15 | Persistent memory | `memory.rs` (175) | rolling voice conversation on disk | `Chats`, `Lessons` | parity |
| 16 | Conversation history | `memory.rs` | last N turns | `Chats`, history window in prompts | parity |
| 17 | Workspace management | `workspaces.rs` (555) | folder-backed workspaces per project | none | candidate, small |
| 18 | Plan management | `agent.rs` | a plan object carried between steps | `Journal.plan` | parity |
| 19 | Tool calling | `agent.rs`, `commands.rs` | one function-call schema, answered once per id | `Live` and `Runner` tool paths | parity; FreeSlide answers once per id too |
| 20 | Model and provider layer | `providers/mod.rs` (1,783) | OpenAI-compatible, OpenCode, keyring-held keys | `Model`, `Decider`, `Prefs` | parity |
| 21 | Local AI providers | `providers/opencode.rs` | a local endpoint | any OpenAI-compatible base URL | parity |
| 22 | Cloud AI providers | `providers/openai_compat.rs` | any compatible cloud endpoint | Gemini and OpenAI-compatible | parity |
| 23 | Offline capability | `audio/*` only | wake word, VAD, STT, TTS offline; everything else needs a model | nothing offline except the app itself | not portable now |
| 24 | Intent routing | `desktop/fast_intent.rs` (873) | sub-millisecond local intent match before any model call | `Aliases`, `Turn`, `Ask` | FreeSlide could adopt the idea cheaply |
| 25 | Permissions and access control | `jobs.rs`, `agent.rs` | a safety gate with an approval channel | `Safety`, `Approval`, `Overlay` ask card | parity |
| 26 | Sensitive information protection | `computer_control.rs` | frame withholding is not present | `Outbound`, `Sensitive`, `Live` frame withholding | FreeSlide ahead |
| 27 | Review Access and Full Access | `jobs.rs` | two modes, review asks first | `Prefs.askRisky` and the safety groups | parity, FreeSlide finer grained |
| 28 | Error handling | `lib.rs`, `agent.rs` | typed errors, retries with a cap | `Crash`, `Failure`, `Retry`, `Deadline` | parity |
| 29 | Recovery | `state.rs` (594), `jobs.rs` | a persisted state machine | `CheckpointStore`, `Interrupted`, `AgentState` | parity; FreeSlide now has the four states |
| 30 | User interruption | `agent.rs`, `live_voice.rs` | interruption flag and audio cut | `Runner.stop`, `Live.cutAudio` | parity |
| 31 | Agent state management | `state.rs` | one authoritative state machine for the runtime | `AgentState` (1 Jan 2027) | parity, one machine for run and call |
| 32 | Real-time feedback | `jobs.rs` step timeline | a live timeline of steps | `Journal`, run card, notification | parity |
| 33 | Screen change detection | `compute_frame_diff_pct` (`computer_control.rs:752`) | per cent of pixels changed | `Screen.diff` and the fingerprint | parity |
| 34 | Performance work | `system_eyes.rs` claims under 25 ms, 0 MB resident | telemetry on the cheap | accessibility walk, unchanged-frame skip | parity, FreeSlide's skip is cheaper |
| 35 | Configuration | `config.rs` (915) | folder-driven asset discovery | `Prefs`, Settings | parity |
| 36 | Extensibility | `shortcuts.rs` (680) | local voice shortcuts run without a model | `Aliases`, `Actions` | candidate |

Beyond the list, three things worth naming: a signed in-app updater (`updater.rs`), a single-instance guard
(`single_instance.rs`), and a keyring wrapper that keeps keys out of the config file (`providers/keyring.rs`).

## 2. What should not be ported, and why

- **The phrase guard against a claimed click** (`agent.rs:1605 looks_like_hallucinated_action`,
  `agent.rs:1649 looks_like_false_click_success`). Jarvis has to read the model's words because it cannot always see the
  result. FreeSlide checks the screen after the action, which is evidence rather than a guess. Porting the phrase guard
  would add a second, weaker test that can disagree with the first.
- **Wake word, VAD, offline STT and local TTS.** Each is a native runtime plus a model file, none of it can be tested on
  the Duzz phone because it has no microphone, and Egyptian Arabic needs a model chosen deliberately. This is the P3
  cost question, not a port.
- **The CDP browser controller.** Android has no Chrome DevTools endpoint to drive in the same way.

## 3. What is worth taking, in order

1. **The intent router** (`fast_intent.rs`): a local match before a model call saves a round trip on the common
   commands, and FreeSlide already has the pieces in `Aliases`.
2. **Workspaces** (`workspaces.rs`): folder-backed units of work map cleanly onto chats and files on Android.
3. **Voice shortcuts** (`shortcuts.rs`): fixed phrases that run an action without a model call, which is both faster and
   cheaper for the owner's credit balance.
4. **The updater and the keyring**: both are Android-solvable with the platform's own tools, and both are real gaps.

## 4. How this audit was checked

File sizes and first-line module documentation were read from the clone on 1 January 2027, and the four function
citations above were confirmed with a search across `src-tauri/src`. Anything described here as absent was searched for
by name and not found. Nothing in this document is a claim about behaviour on a device: Jarvis was read, not run.
