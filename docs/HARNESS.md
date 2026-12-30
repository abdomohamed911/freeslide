# The harness around FreeSlide's model

FreeSlide's model is fixed: whichever model `Model.java` routes to, on whichever endpoint the owner
declared. What can be tuned is everything around it, and that is the harness. This document maps the
harness the way the harness2 method does, names one probe for the task the owner is testing, and
records the rule his phone runs forced on us.

This is documentation. Nothing in the app changed for it. Where the mapping found something plainly
wrong for probing, it is written down at the end instead of being changed.

## 1. The eight slots, as they exist in this code

| Slot | Where it lives | How it reaches the model | Status |
| --- | --- | --- | --- |
| System prompt | `Runner.SYSTEM` (`Runner.java:309`) | sent once per run in `Runner.run()` as `Msg("system", SYSTEM, null)`, and kept as `Journal.systemPrompt` | has a home |
| Tool guidance | the `Commands:` block and the `How to work:` bullets inside the same `Runner.SYSTEM` constant; the surface they describe is `Actions.exec` (`Actions.java:227`) and its cases, with `Actions.OBS` carrying the last result back | same message as the system prompt | has a home, but shares a constant with the slot above |
| Guardrails | `Safety.of` (free, ask, never), `Gate.foreground` (another app, this app, unknown), `Guard.check`, `Policy.of` / `Policy.mustAsk`, `Approval.valid`, `Screen.isPasswordFocused`, `Sensitive`, `Gate.maySendScreen` | they run inside `Actions.gate` before anything is dispatched; the model sees only their refusal text | has a home |
| Memory | `Lessons.relevant(goal, max)` (lessons stored on the phone), `Chats.history(chatId, 14)` (earlier lines of this chat), `Journal` and `Journal.outcomeLine` (this run), `CheckpointStore` (a note for a run that stopped) | lessons are added to the step prompt, the history is added once at the start, the journal is read back each step | has a home, with a gap: lessons are logged by count only |
| Skills | nowhere | nothing | no home |
| Subagents | `Decider.ask` (a side call on the fastest model, once per step, with the goal, the screen and the recent commands), `SecondOpinion` (a second look at one message) | their text comes back to the run as advice | has a home, advisory only |
| Scripts | the command surface itself: `Actions.exec` parses one line per command, `Actions.run` carries it out | the model writes the lines, the app runs them one at a time | partial: commands yes, saved sequences no |
| Plugins | nowhere | nothing | no home |

What each of those means in practice:

- **System prompt.** One string, sent as the first message of every run. It is the only place the
  model is told what it is and what shape a reply must have.
- **Tool guidance.** The command list and the "How to work" rules are in the same string, so today a
  change to one is a change to the other. The commands the model is told about and the commands
  `Actions.exec` accepts are kept in step by hand.
- **Guardrails.** These are the only slot where a change is not a hypothesis to be probed. A guardrail
  is either right or a defect, and the tests in `test/SafetyTest.java`, `test/GuardTest.java`,
  `test/PolicyTest.java`, `test/ConsentTest.java` and `test/GateTest.java` are what says which.
- **Memory.** Two of the three layers are per run: the journal is cleared at the start (`Journal.clear()`),
  and the checkpoint note is deleted when a run ends. Lessons are the only layer that survives across
  runs, and they are stored on the phone.
- **Skills.** There is no selection, no loading and no record of use, so there is no slot to tune yet.
  The nearest thing is the fixed "How to work" prose, which is the same for every task.
- **Subagents.** `Decider` and `SecondOpinion` can suggest and can warn, and neither can touch the phone.
  Their advice is not gated, because it is not an action.
- **Scripts.** A plan line is text. Nothing runs it as a sequence, so the only executable unit is the
  single command.
- **Plugins.** `HttpApi`, `RelayService`, `Live` and `NotifSvc` are fixed surfaces of the app. None of
  them loads code or registers a new command.

## 2. The probe for "open Google and search for latest Barcelona match"

A probe is the same task run twice with exactly one slot different, and the journal deciding which run
was better. One slot per probe, never several, or the contrast cannot be attributed to anything.

**Held fixed for both variants:** the goal text word for word, the model and the route, the app build,
the phone, the starting screen (FreeSlide in front, unlocked, Google and Chrome installed), the step
limit, and the owner's hands off the phone. Two runs per variant at least: one phone run is noise.

### Probe 1: tool guidance

- **A** is the guidance as it stands.
- **B** is the same text with one line added: *"After open, read the screen that comes back. If the
  search field is not in the list, use the app's own search entry rather than the launcher."*
- Nothing else changes.

**The evidence, in journal lines.** The journal is cleared at the start of each run, so copy it out
before the next run starts.

| What it answers | The line to read |
| --- | --- |
| Did the run leave this app's own screen? | `foreground: ...`, and the result of the first `action ...` line |
| Did the open land? | `open: <package> -> ...` and whether it was followed by a hard stop |
| What did it intend? | the `plan: ...` lines, in order |
| What did it touch, and why did it fail? | `action <id> <command> ... [<failure category>]` |
| Did anything refuse it? | `safety: ...`, `cursor: ...` |
| How did it end? | `outcomes: ...`, `task ...`, `finished: ...` |

**What counts as a contrast.** The pair differs if the same decisive line differs in the direction the
hypothesis predicts. For probe 1: variant A reaches a Google results screen and ends `finished: done`
with the results in its evidence, while variant B does not, or the reverse. A pair that differs only in
wording, in the number of `say` lines, or in a step count with the same ending is not a contrast.

### Probe 2: memory

Only after probe 1 is settled, and only if the lesson text can be logged by id.

- **A**: no lesson matches the goal.
- **B**: one lesson: *"Google search: the search field is the element whose description is Search at the
  top; type the query, then press enter."*
- Evidence: `using N lesson(s) from memory` plus the command sequence and the ending, read the same way
  as probe 1.

### Probe 3: the system prompt

Not worth running yet. Slots 1 and 2 share one constant, so a change to the system prompt is also a
change to the tool guidance, and the contrast could belong to either. Split the constant first.

## 3. The rule his phone runs forced

**A change to the model-facing side is a hypothesis until a probe shows a contrast. The journal line is
the evidence, not the impression that it felt better.**

Three phone runs made that rule:

1. **1.41.3.** The setup screen was pressed before the gate, because "ok" was found inside "looks". The
   journal showed a press on FreeSlide's own bubble before any command ran.
2. **1.42.1.** Every observation was `com.freeslide` with 0 elements, and the journal said
   `foreground: no application window answered, so the app in front is unknown`. Every action was
   blocked, including `open` and `key home`, and the run ended in four steps with `stopped: no progress`.
   That line, not the model's prose, is what the fix was built on.
3. **1.42.2.** The requirement was written as a probe first and run against the old commit, where it
   failed: `pick() said "", so open was allowed: false`, exit 1. The same requirement passes now, and
   the run it protects is the one he is about to repeat.

A change with no contrasting journal pair is not an improvement. It is a change, and it has to wait
until a probe can show what it did.

## Plainly wrong for probing, noted and not changed

- `Runner.SYSTEM` holds the system prompt and the tool guidance in one constant, so the two slots cannot
  be probed apart until it is split.
- `Lessons` records how many lessons were used (`using N lesson(s) from memory`) but not which ones or
  what they said, so a memory probe cannot attribute a difference to a lesson.
- `Journal.clear()` at the start of a run means the evidence of the previous run is gone unless it was
  copied out. There is no per-run archive on the phone.
