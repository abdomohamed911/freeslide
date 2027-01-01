# FreeSlide master engineering report

Audited commit: `6786b65` (version 1.44.56, versionCode 123). Branch: `feature/ui-chatgpt`.

**Why this branch.** The master prompt prefers `feature/realtime-agent`. This audit is on `feature/ui-chatgpt`
because every published build, every release tag and every device round to date live there, and moving the audited
build to another branch mid-round would orphan the release pipeline and the tester's installed evidence. `main` has
not been touched and nothing has been merged. The owner can overrule this in one word and the branch will be moved
as a clean, announced step rather than a silent one.

**Evidence labels used in every file here.**
- `SOURCE INSPECTED`: read in the repository at the commit above, with file and line.
- `DUZZ DEVICE TEST PASSED` / `DUZZ DEVICE TEST FAILED`: a round on the Duzz cloud phone reported it, with the build
  named and the journal line or screenshot.
- `OWNER DEVICE`: reported by the owner on his own phone.
- `NOT TESTED`: no round has reported it. Never a pass.
- `BLOCKED`: could not be run on Duzz, with the reason.

**Scope note on the prompt itself.** The master prompt reached this agent truncated, so the section list of this
report is the one below rather than a 33-section list read off the prompt. The prompt's own file names and its
required section list have been requested; this file will be restructured to them rather than kept in parallel.

## Phase 1: architecture and inventory

- `FREESLIDE_ARCHITECTURE_GUIDE.md`: eight diagrams, each with the file and line it was read from.
- `FREESLIDE_FEATURE_MATRIX.md`: every feature with two separate columns, in code and on a phone.

## Phase 2: Jarvis comparison, rebuilt from the Jarvis source

The comparison report the prompt refers to was never delivered, so this is read from
`https://github.com/Slim-Hady/Jarvis` at its default branch (Tauri desktop agent: Rust core in `src-tauri/src`,
React UI in `src/`, 178 files, one Python helper). Every Jarvis claim below names the file; every FreeSlide claim
names the file and line, and a device verdict only where a round reported one.

| Jarvis mechanism | Where it lives in Jarvis | FreeSlide today | Verdict |
| --- | --- | --- | --- |
| Background job coordinator with explicit statuses (`Running`, `WaitingApproval`, `Completed`, …) and a job event stream | `src-tauri/src/jobs.rs` | `SessionService` + `Runner` + `Journal.State` (RUNNING, WAITING, PAUSED, DONE, FAILED, STOPPED, INTERRUPTED) | present in both; FreeSlide's states are device-proven (INTERRUPTED, STOPPED, DONE all seen) |
| Safety gate approval channel before an action | `jobs.rs` (`WaitingApproval`), `agent.rs` | `Safety.java:27`, `Overlay` ask card, `Actions.gate` | present in both; FreeSlide's Allow once path is device-proven (31 Dec), send/pay/delete approvals are NOT TESTED |
| Detection of a model claiming a click that did not happen | `agent.rs:1649` `looks_like_false_click_success`, `agent.rs:1605` `looks_like_hallucinated_action` | `Outcome.classify` + `Screen.diff` + `Gate.stillNotThere` + `Report.check`/`Evidence.pick` | FreeSlide decides from the screen rather than from the model's phrasing, which is stronger; the phrase-level guard is not needed here because the model writes commands, not claims |
| Screen vision with unchanged-frame skip | `live_voice.rs` + `computer_control.rs` `compute_frame_diff_pct` | `Live.java:1008`: fingerprint compare, `MIN_FRAME_MS`, heartbeat | present in both. FreeSlide skips on the accessibility fingerprint, Jarvis on pixel diff; FreeSlide's version is cheaper and is device-proven to open a session (1 Jan) |
| Opt-in screen sharing toggle during a call | `live_voice.rs` `set_screen_vision` | not found: frames are sent whenever the session is open | gap, small: a toggle that stops the frame loop |
| Frame withheld when the screen holds something sensitive | not found in Jarvis | `Live.java:1023` `Outbound.allowImage` | FreeSlide only, and it is a real protection |
| Rolling conversation memory on disk | `memory.rs` (`conversation.json`, 24 entries) | `Chats.java`, `Lessons.java` | present in both |
| Single state machine owning assistant state | `state.rs` | `SessionMachine.java` | present in both |
| Wake word (offline, open-vocabulary) | `audio/openwakeword.rs`, `wake_word.rs` | none | gap, large: a build, not a fix |
| Offline STT and TTS (Whisper, Piper) | `audio/stt.rs`, `tts.rs`, `sherpa_ffi.rs` | none; Live API only, plus `VoiceFallback` | gap, large; the owner has not asked for offline voice |
| Audio gate so the agent does not hear itself | `audio/capture.rs`, `live_voice.rs` | `Overlay.muteForCall` mutes during a call; the mic streams during playback was an earlier fault, fixed | partially present |
| Browser control through CDP | `cdp_browser.rs`, `browser_bridge.rs` | `Screen`/`Actions` drive the phone's own browser | different platform, not a gap |
| Web research tool | `web_research.rs` | `Web.java`, `Grounded.java` | present in both; FreeSlide's grounded path is failing on device (404, 1 Jan) |
| Workspaces | `workspaces.rs` | `Chats` | equivalent for this product |

### What the comparison actually recommends

1. **Build the opt-in screen-sharing toggle for a live call.** It is the one Jarvis mechanism that is both small and
   absent here, and it also removes a privacy question the owner has not asked yet.
2. **Do not port the false-click phrase guard.** FreeSlide verifies from the screen, which is the stronger form of
   the same idea; adding phrase matching would be a second, weaker check.
3. **Do not port wake word or offline STT/TTS now.** They are builds of weeks, they need audio work that cannot be
   tested on Duzz (no microphone), and nothing in the owner's requests asks for them.
4. **Keep FreeSlide's frame withholding and fingerprint-based skip.** They are ahead of the reference, and the
   comparison should say so rather than flatten both into "screen vision present".

## Sections still to be written

- Phase 3: gap analysis and the prioritised plan, including the two findings that are builds rather than fixes (the
  Quick Settings tile, which does not exist in the source at all, and the ignored `sessionResumptionUpdate`).
- Phase 4: implementation, one commit per item.
- The QA report and bug tracker, whose device sections stay empty until the tester's evidence arrives.
- The performance and security audit: real numbers where measurable, "not measured" where not, and not one invented
  figure.
- The release checklist, and the verdict.
