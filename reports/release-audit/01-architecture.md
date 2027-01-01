# FreeSlide: architecture from source

Read at commit `249e167` (version 1.44.56, versionCode 123), branch `feature/ui-chatgpt`.
Scale: 143 Java classes, 27,581 lines under `app/src/main/java/com/freeslide/`, 122 test classes under `test/`,
4 XML layouts (the screens are built in code), no third-party dependency beyond the Android platform and
`org.json`.

## 1. System context

```mermaid
graph TD
  Owner[Owner: types or speaks] --> App[FreeSlide app]
  App -->|HTTPS| Provider[OpenAI-compatible endpoint<br/>Gemini via its compatible API]
  App -->|WSS BidiGenerateContent| Live[Gemini Live API]
  App -->|HTTPS| Grounded[Gemini grounded search]
  App -->|HTTPS| WebSearch[Plain web search]
  App -->|AccessibilityService| Phone[Every app on the phone]
  App -->|NotificationListenerService| Shade[Notification shade]
  App -->|HTTP on the phone| OtherApp[Another app or a tunnel]
  Phone --> App
  Shade --> App
  Local[On-device files: chats, journal, credits, checkpoints, lessons] --- App
```

## 2. Component map

```mermaid
graph LR
  subgraph UI
    MainActivity
    SetupActivity
    SetupWizardActivity
    SessionActivity
    LogsActivity
    RecapActivity
    MemoryActivity
    VoicePickerActivity
  end
  subgraph Core
    Runner
    Actions
    Model
    Decider
    Report
    Task
  end
  subgraph Device
    Screen
    Cursor
    Overlay
    NotifSvc
    SessionService
  end
  subgraph Money
    Credits
    CreditStore
    CreditFiles
    Prices
  end
  subgraph Storage
    Chats
    Journal
    CheckpointStore
    Lessons
    Prefs
  end
  MainActivity --> Runner
  MainActivity --> Model
  Runner --> Model
  Runner --> Actions
  Runner --> Decider
  Actions --> Screen
  Actions --> Cursor
  Actions --> Overlay
  Screen --> Cursor
  Runner --> Report
  Model --> Credits
  Decider --> Credits
  Credits --> CreditStore
  CreditStore --> CreditFiles
  MainActivity --> Chats
  Runner --> Journal
  Runner --> CheckpointStore
  Runner --> Lessons
  NotifSvc --> MainActivity
  SessionService --> Runner
```

## 3. The task loop

```mermaid
sequenceDiagram
  participant U as Owner
  participant M as MainActivity
  participant S as SessionService
  participant R as Runner
  participant Mo as Model
  participant A as Actions
  participant Sc as Screen
  U->>M: sends a task
  M->>M: writes the recovery note (CheckpointStore.write)
  M->>S: start(goal, plan, chat)
  S->>R: new Thread(run)
  loop every step, while !stop
    R->>Sc: read the screen (windows, ranked, numbered)
    R->>Mo: prompt + element list
    Mo-->>R: 1-3 commands
    R->>A: exec each command
    A->>Sc: press / type / open / keys
    A-->>R: result + verdict
    R->>R: journal, progress check, checkpoint
  end
  R->>M: Report.build(closing, evidence, why, end)
```

Evidence: `Runner.java:658` (`while (!stop)`), `Runner.java:222` (`Actions.exec`), `Report.java:113`
(`Report.build`), `MainActivity.java:465` (note written at send).

## 4. Reading the screen

```mermaid
flowchart TD
  W[getWindows: every window but this app's and overlays] --> BFS[Breadth-first walk, depth 18]
  BFS --> Worth{worthShowing: clickable, editable, or labelled}
  Worth -->|yes| Num[Numbered in reading order]
  BFS -->|caps hit| Band[Second pass: keep the top and bottom 15 per cent]
  Band --> Num
  Num --> Obs[Observation: element list + fingerprint + screenshot]
  Obs --> Prompt[Prompt to the model]
  Obs --> Voice[Live voice: dumpForVoice]
```

Evidence: `Screen.java:690` (`readScreen`), the band pass added in `Screen.java` at the truncated-walk branch,
`Screen.java:1532` (`snapshot`), `Observation.java`.

## 5. Live voice

```mermaid
sequenceDiagram
  participant U as Owner
  participant SA as SessionActivity
  participant L as Live
  participant W as Ws
  participant G as Gemini Live
  U->>SA: presses Live
  SA->>L: start
  L->>W: TLS socket
  L->>G: setup: model, generationConfig{responseModalities, speechConfig}, systemInstruction, tools, sessionResumption, transcriptions
  G-->>L: setupComplete
  loop each second
    L->>G: audio chunk
    L->>G: screen frame (JPEG)
    G-->>L: audio, transcriptions, tool calls
    L->>L: run(command) through the same Actions gate
  end
```

Evidence: `Live.java:424` (`setup`), `Ws.java`, `SessionMachine.java`, `SessionActivity.java`.

## 6. Money

```mermaid
flowchart LR
  Ask[Any model call] --> Reserve[Credits.reserve: id, credits, micro-dollars]
  Reserve -->|OK| Call[The call]
  Reserve -->|refused| Refuse[Plain sentence, no call]
  Call -->|usage reported| Settle[Credits.settle at the provider's number]
  Call -->|refused before work| Refund[Credits.refund]
  Call -->|unknown| Pending[Credits.settleUnknown at the estimate]
  Settle --> Store[CreditStore to CreditFiles on disk]
  Refund --> Store
  Pending --> Store
```

Evidence: `Credits.java:278` (`reserve`), `CreditStore.java`, `CreditFiles.java`, `Prices.java`.

## 7. Approvals and safety

```mermaid
flowchart TD
  Cmd[Command] --> Safe{Safety.group: send, pay, delete, call, install}
  Safe -->|harmless| Do[Run it]
  Safe -->|needs a yes| Ask[Overlay or in-chat card: Allow once / Always / No]
  Ask -->|yes| Do
  Ask -->|no| Refused[Actions.refused, run stops or works around]
  Safe -->|sensitive field| Block[Sensitive: never typed]
```

Evidence: `Safety.java:27`, `Sensitive.java`, `Overlay.java:21`, `Actions.java:34` (`gate`).

## 8. Recovery

```mermaid
sequenceDiagram
  participant U as Owner
  participant M as MainActivity
  participant C as CheckpointStore
  participant S as SessionService
  U->>M: sends a task
  M->>C: write the note at send
  S->>C: write again with step and last action
  Note over M: the process is killed
  U->>M: opens the app
  M->>C: read
  M->>M: INTERRUPTED card with RESUME and STOP
  U->>M: RESUME
  M->>S: start with the note's goal
```

Evidence: `CheckpointStore.java:60`, `Checkpoint.java`, `MainActivity.java:1083` (`recover`), `Interrupted.java`.

## What this map does not claim

Every diagram above is a reading of the source at that commit. It says what the code is arranged to do, not that
the arrangement works on a phone. Where a round has shown a part failing, the failure is in
`02-feature-inventory.md` against the feature, with the round and the journal line.
