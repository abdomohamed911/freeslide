# The UI as it stands: the no-regression checklist

Every screen, every control and everything it calls, taken from the code on this branch before any
redesign work. Each line has to still be reachable, and still do the same thing, when the redesign is
done. Anything the redesign cannot carry over is listed as left out, not quietly dropped.

## Screens

| Screen | How its content is built | Controls and what they call |
| --- | --- | --- |
| `MainActivity` | `R.layout.activity_main` | `menu` opens the drawer; `newChat` starts a chat (`Chats.openId`); `chatTitle` shows the chat name; `chip` shows the model; `live` opens the voice screen; `mic` starts voice; `goal` is the input; `send` sends the goal; `stop` stops the run (`Runner.stop`); `setupCard` / `setupBtn` / `setupWarn` lead to setup; `chatScroll` / `chatList` are the conversation; `drawer`, `scrim`, `drawerChats` are the drawer; `menuLogs`, `menuMemory`, `menuSettings` navigate |
| `SessionActivity` | built in code (`build()`) | voice screen: Pause, Close, Microphone, and the state captions Ready, Connecting, Listening, Working, Paused, Ended, Stopped |
| `SetupWizardActivity` | built in code (`build()`) | the first-run wizard, ending in `SetupActivity` |
| `SetupActivity` | `R.layout.activity_setup` | `aiKeyView`, `apiToken`, `apiNew`, `apiSwitch`, `apiHint`, `apiLan`, `baseUrl`, `model`, `testModel`, `testModelOut`, `testResult`, `key`, `save`, `test`, `revoke`, `relayKey`, `relayUrl`, `relaySwitch`, `relayHint`, `askRisky`, `cleanMode`, `notifAccess`, `notifState`, `rows`, `root` |
| `LogsActivity` | `R.layout.activity_logs` | `back`, `status`, `plan`, `runs`, `log`, `promptView`, `copyPrompt`, `copyReply`, `copyLog`, `modelChip`, `root` |
| `MemoryActivity` | `R.layout.activity_memory` | `back`, `list` (lessons: edit and delete), `root` |

## Overlays, cursor and system surfaces

| Surface | Public API | Used for |
| --- | --- | --- |
| `Overlay` | `showPointer`, `showStatus`, `showLine`, `hideAfter`, `extendPointer`, `cancelAsk`, `confirm`, `hide` | the pointer, the status line, the approval card |
| `Cursor` | `get`, states `PLANNED`, `EXECUTING`, `VERIFIED`, `FAILED`, `CANCELLED` | the travelling cursor and its result marks |
| `Pointer` | a `View`, drawn by `Cursor` | the pointer shape itself |
| `VoiceTile` | `TileService`: `onStartListening`, `onClick` | the quick-settings tile that starts voice |
| `NotifSvc` | `NotificationListenerService`: `onListenerConnected`, `onNotificationPosted` | reading notifications for the agent, never pressing them |

## Dialogs (9 `AlertDialog` sites)

Rename chat, delete chat, edit lesson, delete lesson, the consent and approval question, and the
remaining setup prompts. Each one's title and buttons are part of the checklist: the approval dialog is
the engine's, and the redesign restyles it rather than replacing it.

## Layouts and drawables

Layouts: `activity_main`, `activity_setup`, `activity_logs`, `activity_memory` (voice and wizard are
built in code).
Drawables: `bg_btn`, `bg_btn_accent`, `bg_btn_danger`, `bg_bubble`, `bg_bubble_you`, `bg_card`,
`bg_chip`, `bg_input`, `bg_row`, `ic_launcher_foreground`, `ic_stat`.

## Colour

`values/colors.xml` holds one dark palette (`bg`, `card`, `card2`, `line`, `text`, `dim`, `accent`,
`accent_dim`, `good`, `warn`, `bad`). There is no `values-night`, so the app is dark only today. 31
colour sites are hardcoded in Java rather than read from resources, including `SessionActivity`'s
background and chip colours and `Cursor`'s five state colours.

## View IDs the code depends on

`aiKeyView apiHint apiLan apiNew apiSwitch apiToken askRisky back baseUrl chatList chatScroll chatTitle
chip cleanMode content copyLog copyPrompt copyReply drawer drawerChats goal key list live log menu
menuLogs menuMemory menuSettings mic model modelChip newChat notifAccess notifState plan promptView
relayHint relayKey relaySwitch relayUrl revoke root rows runs save scrim send setupBtn setupCard
setupWarn status stop test testModel testModelOut testResult`

Every one of these is referenced from Java. A redesign may rename them only together with every caller.

## What the engine does not have, so the redesign leaves it out

- No plan-level pause point other than `Runner.requestPause` and `Runner.requestResume`; no "step back".
- No per-step retry that is safe for a phone action that may already have happened.
- No streaming token callback into the chat for a task run: the chat shows what has arrived.
- No voice name setting anywhere in the code (checked: no voice parameter is sent in the Live setup).
- No manual theme switch in preferences.
- No separate model-intensity value: the models that exist are the configured ones.
