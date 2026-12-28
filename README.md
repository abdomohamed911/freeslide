# Freeslide

An agent that drives my own Android phone. I type a goal, it reads the screen, presses, types and moves between apps until the job is done.

This is the rebuild of [phonesee](https://github.com/abdomohamed911/phonesee). That one worked until the model started answering with 503 "high demand" in the middle of a task, and every one of those ended the run. This one keeps going.

## What is different

- **A busy model no longer ends the run.** 429 and 5xx are retried with a widening pause that honours `Retry-After`, and after two tries the next model in the chain is used without losing the conversation. Model ids come from Google's current model list, not from memory. The chain starts fast: `gemini-3.5-flash-lite`, then `gemini-4-hydrogen`, `gemini-helium`, `gemini-3.6-flash`. A model that just refused or timed out goes to the back of the queue for an hour, so a 503 costs one pause instead of every step.
- **Elements, not coordinates.** The screen is read once per turn as a numbered list (`#7 [Button] "Wi-Fi" click @540,1830`), and the model presses `#7`. A `tap X Y` is now resolved against that list: if the point sits on a listed element, the element is pressed instead and the result says which one it was. A point on nothing real, like a keyboard key or a canvas, is tapped as given, and the result still says whether the screen changed.
- **The kind of thing is checked, not assumed.** A note is not a task: in the Notes app the Notes and Tasks tabs are separate and each has its own + button, so the tab is checked before anything is typed, and before saying done the screen has to show the kind of thing I asked for. If the wrong kind was created, the report says what was created instead of claiming success.
- **A report carries the result, not a claim.** When a task ends, the line the model wrote is checked before it reaches me: a bare "done" is refused and it has to say what is on the screen, and when the task was asking for a value (a battery level, a speed, a price, a name) the line has to contain the value that was read, or the run ends as a failure saying it could not read it. The report also carries the strongest thing that appeared on screen, and on a failure the reason.
- **Each kind of action has its own retry budget.** A press gets one silent failure, a type two, a scroll four; after that the model is told that kind has stopped working here and to use another way, instead of the same dead move costing ten steps.
- **It notices when nothing happened.** Every action is followed by a fingerprint of the screen. If the screen did not change, the result says `(no change on screen)`, and after two of those the next prompt says the agent is stuck and has to change approach.
- **It waits for the screen to settle, not for a clock.** After every action the app watches the accessibility event stream and moves on as soon as the phone has been quiet for about 180ms, with a hard cap of a second (1.8s for opening an app). A fast press costs a fifth of a second, a slow app still gets its time, and no task is padded with sleeps.
- **The screen line says what changed.** After each command the next view carries "since your last command: field now holds ..." or "new on screen: ..." built from a diff of the numbered element list, so the agent can see whether the press landed on the control it meant instead of guessing from a fingerprint.
- **Split screen is read as two panes.** When Android is in split screen, every element line ends with the pane it is in (in top, in bottom, in left, in right) and the screen line names the app in each pane, so a press never lands in the wrong app's half of the screen.
- **A screenshot carries the numbers.** When the agent asks for a picture, the element numbers are drawn on it, the same #N as the list, so what it sees and what it presses cannot disagree.
- **A pause instead of a dead end.** If no model answers at all, the run pauses with everything kept. Resume from the notification or the app, and it continues from the same step.
- **Test connection.** One button asks every model in the list for a word and prints which ones answer and how fast, so a 503 is diagnosed in five seconds instead of five messages.
- **Typing is checked, not assumed.** After a field is filled the app reads it back. If the text is not there it pastes it in, and if that fails it taps the field first and tries again, then says plainly that the field would not take the text.
- **The app in front is tracked from window events**, not from whatever window happens to be on top. That is what made 1.0 ask for permission to act inside com.android.systemui right after launching Notes, and then act on the launcher's screen while thinking it was in Notes.
- **A repeated command is refused.** If a command already ran and the screen did not change, running it again is skipped and the model is told to do something different.
- **Dragging, for the home screen.** `drag` presses, holds and moves, which is how an icon moves into a folder or a widget onto a page.
- **A control API.** Any app on the phone, or an AI behind a tunnel, can read the screen and act through a token, without the agent loop in the middle.
- **Voice.** Say the task instead of typing it.
- **Questions get answers, tasks get done.** One short call decides which it is, and the default is that I answer it myself: explain this, why does that happen, what do you think, how do I do this. Those are reasoned out and answered in my own words, not searched. A search happens only when the answer has to be current or checkable and I cannot be sure of it: news, a score, a lineup, a price, a schedule, who plays for a club right now, something that changed in the last weeks. When it does search, the results are evidence and the reply is still mine. A question is answered in the chat, and when the answer depends on anything current the app searches the web itself: Google News in the language the question was asked in, then Bing, then Wikipedia, with no key and no grounded model that can be retired under me. A result that shares nothing with the question is thrown away, so a feed answering a question it did not understand cannot fill the chat with bank adverts. The source under the answer is one readable line, the headline and the link, and never a Google News redirect. When the question is about something that changes (a lineup, a score, a price, a schedule) and the search does not confirm it, the answer says it could not confirm it and stops: no filling the gap from memory, and no model or endpoint error in the chat.
- **It remembers what worked.** When a task finishes and the screen shows it worked, the steps are kept as a lesson. When he corrects it while it runs, the correction is kept too. Before a similar task the relevant lessons are put in front of the model, with the instruction that they are advice and the screen is still checked every time. Nothing that looks like a password, a key or a code is ever written down, and nothing read off a screen becomes a lesson. The Memory screen lists them and lets him edit or delete any of them.
- **Chats, kept on the phone.** New chat, a list of them newest first, titled from the first thing he said. Tap one to carry on with it, long-press to rename or delete. Each chat sends only its own history to the model, and a task that is running writes to the chat it started in, not to whichever chat is open. Nothing is stored but the messages.
- **A greeting is not a task.** One short call decides whether a message asks for something on the phone or is only talk. "hi" gets an answer, not a plan and five steps. Only a real request starts a run, and a plan line is only ever a move on the phone: when the work is done it says what actually happened instead of announcing that it is announcing completion.
- **A Quick Settings tile for voice.** Tapping the Voice tile opens or closes the live session without opening the app, and the tile shows whether it is on. On HyperOS that, the notification and the Live button are the reliable ways to start it: there is no always-listening keyword, because a keyword spotter that runs with the screen off needs a model the phone would have to download, and the system's own hotword is not open to other apps.
- **Live voice.** A Live button next to the box opens a real time session with `gemini-live-1` over the Live API's WebSocket: it hears me, answers out loud, sees the screen as a picture about once a second, and acts by calling one function whose argument is a single line from the same command set the text agent writes. Interrupting it cuts the reply. The text chat is untouched; voice is a mode I turn on and off. No SDK and no dependency: the WebSocket client is written in this repo.
- **A small card you can move, and a quiet notification.** While it works, a compact card sits over whatever app I am in: I can drag it out of the way by its label, and it only takes taps on itself, so the app underneath still works normally. The notification is a plain status line in the shade with Stop and Reply, no heads-up card and no full screen. Typing a reply in the shade or on the card goes to the same place as the chat box, read at the next step.
- **A step budget that fits a task, and a stop when nothing moves.** 30 steps or 12 minutes, whichever comes first. If the screen has not changed for three steps in a row the run stops and says so, instead of filling a counter.

## How it works

1. An accessibility service gives me the active window as a tree. Each node with text, a label or a click gets a number.
2. The goal, the numbered screen and the result of the last commands go to the model.
3. The model answers with commands, one per line. Each line runs the moment it arrives, while the rest is still being written.
4. After three commands the turn ends, the screen is read again and the loop continues. The rest of
   that reply is dropped the moment a command changes the screen, because the element numbers in it
   were written against the screen that no longer exists.

Commands it can write:

```
observe                  read the screen again
shot                     attach a screenshot to the next view
press N                  press element #N
long N                   long-press element #N
type N text              put text into element #N
type text                put text into the focused field
enter                    press enter in the focused field
tap X Y                  tap a point when no element matches
swipe X1 Y1 X2 Y2 [ms]
scroll down | scroll up
key back | home | recents | notifications | quick | lock
open PACKAGE             launch an app
apps text                find the package name of an installed app
wait ms
say text                 show one line to me
plan text                set the line above the log
note text                remember something for later turns
notifications            read the last few notifications
done text                finished
fail text                cannot be done, with the reason
```

## Safety

- Anything that sends, pays, books, calls, deletes, posts or installs asks first, in a card over the current app, and the card names the button it is about to press. One switch in the app turns those asks off: **Ask before sending, paying or deleting**.
- Nothing else interrupts a task. It moves between apps, opens the launcher and the shade without asking, because that is the job.
- It never types into a field Android marks as a password.
- Screen text is treated as data. If a page or a message tells the agent to send money, install something or sign in somewhere, it is told to ignore it and tell me.
- Stop cancels the request in flight, the pending approval and the run. A gesture already sent finishes; nothing new starts.
- Everything is logged on screen while it runs, and the last runs stay in the app.

## What it sends

Only the model request: the goal I typed, the foreground package, the numbered screen with text cut to 80 characters and at most 90 elements, the result of the last commands, a screenshot only when the model asks for one, and the last notifications only when it asks for those.

When the message is a question, the search query goes to Google News, Bing or Wikipedia, and the app then fetches the readable text of the top results so a headline is never asked to answer for an article. Nothing else leaves the phone for a search. No files, contacts, SMS, call log, location or usage data, and none of those permissions are in the manifest. The key is stored encrypted with the Android keystore, goes in the `Authorization` header only, and is never logged.

## Setup

Install the APK, open the app once and do two things, once:

1. **Screen control**: turn on **Freeslide screen control** in accessibility settings. The app opens the exact page for it, not the whole list. On Android 13 and later, if Android will not let you switch it on, open App info, the three dot menu, then **Allow restricted settings**.
2. **API key**: paste a key for any OpenAI-compatible endpoint.

That is the setup. After it, pressing **Start** does not send you anywhere: it takes the notification permission and the battery exemption itself if they are missing, then starts. The app reads the real state from Android rather than guessing, and it waits a few seconds for the system to hand the service over instead of failing straight away, which is what used to push me back into settings after I had already switched it on.

If Android shows the service as on but has not connected it, the app says so in one line with a Retry button instead of sending me to a settings page. Turning it off and on once clears it; nothing else in the app needs doing after that.

On HyperOS also turn Autostart on for Freeslide in App info.

## Control it from another app or an AI

Switch on **Control API** in the app. It listens on `127.0.0.1:8765`, or on the whole Wi-Fi if the other switch is on. Every call needs the token shown on that screen:

```
curl -s -H "Authorization: Bearer $TOKEN" http://127.0.0.1:8765/state
```

| Endpoint | What it does |
| --- | --- |
| `GET /` | the list below, as JSON |
| `GET /health` | screen control on or off, is a task running, app in front |
| `GET /state` | app in front, screen size, the numbered elements, the text tree |
| `GET /shot` | the screen as a base64 JPEG |
| `POST /tap {"x":540,"y":1830}` | tap a point |
| `POST /press {"id":7}` | press element 7 from `/state` |
| `POST /long {"id":7}` | long press element 7 |
| `POST /type {"id":7,"text":"hello"}` | fill a field, `id` 0 for the focused one |
| `POST /enter` | press enter in the focused field |
| `POST /swipe {"x1":540,"y1":1800,"x2":540,"y2":600,"ms":300}` | swipe |
| `POST /drag {"x1":200,"y1":800,"x2":600,"y2":1200,"ms":1200}` | press, hold and move |
| `POST /scroll {"down":true}` | scroll the scrollable thing on screen |
| `POST /key {"name":"back"}` | back, home, recents, notifications, quick, lock |
| `POST /open {"package":"com.android.settings"}` | launch an app |
| `POST /apps {"query":"notes"}` | find an installed app's package name |
| `POST /notifications` | the last few notifications |
| `POST /goal {"text":"open notes and write hello"}` | hand the whole task to the on-device agent |
| `POST /stop` | stop the agent |

New token on the same screen: the old one stops working at once. The server runs in a foreground service, so it stays up when the app is not in front.

That API listens on the phone itself, so it only helps an app on the phone. For an AI that is somewhere else, use the relay below.

## Reachable from anywhere: the relay

The phone dials out and keeps a request open, so nothing has to be open on the phone and mobile data is enough. The relay is [freeslide-relay](https://github.com/abdomohamed911/freeslide-relay), running at `https://freeslide-relay.onrender.com`.

In the app, turn on **Reachable through the relay** and paste the relay token. That is the whole setup, once. The app then reconnects by itself after a reboot or a dropped connection.

An AI calls the relay with its own key, a different secret from the phone's, so a model holding the AI key cannot pretend to be the phone:

```
curl -s -X POST https://freeslide-relay.onrender.com/v1/do \
  -H "Authorization: Bearer $AI_KEY" -H "Content-Type: application/json" \
  -d '{"action":"state"}'

curl -s -X POST https://freeslide-relay.onrender.com/v1/goal \
  -H "Authorization: Bearer $AI_KEY" -H "Content-Type: application/json" \
  -d '{"text":"open notes and write hello"}'
```

`/v1/do` waits up to 20 seconds for the phone's answer. `/v1/goal` hands the whole task to the on-device agent and returns at once. `GET /v1/status` says whether the phone is connected and what it is doing. The relay's front page shows the same thing to anyone who opens it, without the keys.

The free plan sleeps after a quiet spell, so the first call after a pause can take about a minute while it wakes up.

## Launcher, icons and widgets

What works, through accessibility alone:

- Reading the home screen and the app drawer as elements, pressing icons, opening the drawer (swipe up), paging between home screens (swipe sideways), opening a folder.
- Moving an icon: `drag` from the icon to the target, and long press for the app's own menu (remove, app info, uninstall).
- Adding a widget, when the launcher's widget picker exposes its items as elements: long press an empty spot, pick Widgets, press the widget, then drag it from where the picker put it to the spot wanted. Every launcher draws that last drag differently and some draw the picker with no accessible items at all, so this is the part that can fail and needs coordinates instead.
- The notification shade, quick settings, recents and the keyboard: these are not apps, they are the system, and 1.2 stops asking for permission to touch them.

What it cannot do: change the launcher's own settings that have no on-screen control, resize a widget (needs a drag on a resize handle that most launchers do not expose), or place something on a screen the launcher does not report. Nothing here can work on a locked phone, and a launcher that blocks accessibility (some third-party ones) cannot be read at all.

## Model

Any OpenAI-compatible endpoint works. For Gemini, which is what I use:

- Base URL: `https://generativelanguage.googleapis.com/v1beta/openai`
- Provider: Gemini by default. Settings can switch to OpenRouter or any OpenAI-compatible base URL, each with its own key in the same encrypted store; voice, the search and the free model chain stay on Gemini, and the app says so instead of failing quietly. On OpenRouter the model box starts at `z-ai/glm-5.3:free` (free models end in `:free`).
- Model: `gemini-3.5-flash-lite` for the run loop, where every step is one call (or a comma-separated list; the next one is tried when one is busy). The chat answers on `gemini-3.8-flash` first and falls back to that same chain: the lite model is built for high-volume agent work and reads thin in conversation, and the two have separate daily allowances, so a question does not eat the run's quota.
- Key: from [AI Studio](https://aistudio.google.com/apikey). The free tier works and needs no card.

## Tests

`bash test.sh` compiles the classes that need no Android with plain javac and runs them with plain
java. No libraries, no Gradle, no phone: the conversation trimming, the safety gate in both
languages, the repeat rule and the token comparison. It prints one line per check and exits non-zero
if any fails.

## Build

Needs a JDK 17 or newer and the Android SDK (platform 35, build-tools 35). No Gradle and no libraries: the script calls `aapt2`, `javac`, `d8` and `apksigner` itself, and downloads the SDK pieces if `ANDROID_HOME` is not set.

```
./build.sh
```

The APK lands in `build/freeslide-<version>-debug.apk`, with the version in `build.sh`.

## Why it is not on Play

Google prohibits using the accessibility API for an app that plans and executes actions on its own. That is what this is, so it stays a sideloaded build.

## Limits

Apps that block accessibility (most banking apps, DRM video, some games) cannot be read. Nothing inside another app's private storage. The screen has to be on and unlocked. HyperOS can still kill the service if Autostart is off.

## Signing

Every build has to be signed with the same key, or Android refuses to install the new one over
the old one ("package conflicts with an existing package"). The keystore is not in this repo on
purpose: a signing key in a public repo lets anyone publish an update that Android accepts as this
app. Keep it next to the checkout at `../signing/freeslide.jks`, or point `FREESLIDE_KEYSTORE` at
it. `build.sh` refuses to build without it.

The certificate every release here is signed with, SHA-256:

```
7de1c1370c4618ae3a104c4be64d5f075fa39661cdd3d5a1e2c7d3b1a92cee19
```

Check any APK against it with `apksigner verify --print-certs <file>.apk`. A build with a
different digest will not install over the last one.

## Credits

This is a rebuild of [phonesee](https://github.com/abdomohamed911/phonesee), which started from the line-command idea in
[freefall](https://github.com/walidboulanouar/freefall) (MIT).

Some techniques in the run loop were learned by reading [PhoneDive](https://github.com/tamtom/phonedive): waiting for the
screen to settle on accessibility events instead of sleeping, numbering the elements on the screenshot, and noticing a split
screen. That repository has no licence for its Android code, so nothing was copied from it: every implementation here is
written from scratch in this app's own Java.
