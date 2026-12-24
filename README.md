# Freeslide

An agent that drives my own Android phone. I type a goal, it reads the screen, presses, types and moves between apps until the job is done.

This is the rebuild of [phonesee](https://github.com/abdomohamed911/phonesee). That one worked until the model started answering with 503 "high demand" in the middle of a task, and every one of those ended the run. This one keeps going.

## What is different

- **A busy model no longer ends the run.** 429 and 5xx are retried with a widening pause that honours `Retry-After`, and after two tries the next model in the chain is used without losing the conversation. Model ids come from Google's current model list, not from memory. The chain starts fast: `gemini-3.5-flash-lite`, then `gemini-4-hydrogen`, `gemini-helium`, `gemini-3.6-flash`. A model that just refused or timed out goes to the back of the queue for an hour, so a 503 costs one pause instead of every step.
- **Elements, not coordinates.** The screen is read once per turn as a numbered list (`#7 [Button] "Wi-Fi" click @540,1830`), and the model presses `#7`. Taps by pixel are still there for canvases, but the model no longer has to guess where a button is.
- **It notices when nothing happened.** Every action is followed by a fingerprint of the screen. If the screen did not change, the result says `(no change on screen)`, and after two of those the next prompt says the agent is stuck and has to change approach.
- **A pause instead of a dead end.** If no model answers at all, the run pauses with everything kept. Resume from the notification or the app, and it continues from the same step.
- **Test connection.** One button asks every model in the list for a word and prints which ones answer and how fast, so a 503 is diagnosed in five seconds instead of five messages.
- **Voice.** Say the task instead of typing it.
- **A step budget and a clock.** 60 steps or 12 minutes, whichever comes first, so a confused run cannot spin forever.

## How it works

1. An accessibility service gives me the active window as a tree. Each node with text, a label or a click gets a number.
2. The goal, the numbered screen and the result of the last commands go to the model.
3. The model answers with commands, one per line. Each line runs the moment it arrives, while the rest is still being written.
4. After four commands the turn ends, the screen is read again and the loop continues.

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

- Anything that sends, pays, books, calls, deletes, posts or installs asks first, in a card over the current app. The card shows the button it is about to press.
- The first action inside an app asks once per session. Banking and payment apps ask every time.
- It never types into a field Android marks as a password.
- Screen text is treated as data. If a page or a message tells the agent to send money, install something or sign in somewhere, it is told to ignore it and tell me.
- Stop cancels the request in flight, the pending approval and the run. A gesture already sent finishes; nothing new starts.
- Everything is logged on screen while it runs, and the last runs stay in the app.

## What it sends

Only the model request: the goal I typed, the foreground package, the numbered screen with text cut to 80 characters and at most 90 elements, the result of the last commands, a screenshot only when the model asks for one, and the last notifications only when it asks for those.

No files, contacts, SMS, call log, location or usage data, and none of those permissions are in the manifest. The key is stored encrypted with the Android keystore, goes in the `Authorization` header only, and is never logged.

## Setup

Install the APK, then open the app and use **Setup and permissions**:

1. **Screen control**: Settings, Accessibility, turn on **Freeslide screen control**. On Android 13 and later, first open App info, the three dot menu, **Allow restricted settings**, or the toggle stays greyed out.
2. **Notifications**: only needed if I want it reading notifications.
3. **Battery**: allow unrestricted, or the system can freeze a run.
4. **API key**: paste a key for any OpenAI-compatible endpoint on the main screen.

On HyperOS also turn Autostart on for Freeslide in App info.

## Model

Any OpenAI-compatible endpoint works. For Gemini, which is what I use:

- Base URL: `https://generativelanguage.googleapis.com/v1beta/openai`
- Model: `gemini-3.5-flash-lite` (or a comma-separated list; the next one is tried when one is busy). If the fast model makes weak decisions, put `gemini-4-hydrogen` first.
- Key: from [AI Studio](https://aistudio.google.com/apikey). The free tier works and needs no card.

## Build

Needs a JDK 17 or newer and the Android SDK (platform 35, build-tools 35). No Gradle and no libraries: the script calls `aapt2`, `javac`, `d8` and `apksigner` itself, and downloads the SDK pieces if `ANDROID_HOME` is not set.

```
./build.sh
```

The APK lands in `build/freeslide-1.0.0-debug.apk`.

## Why it is not on Play

Google prohibits using the accessibility API for an app that plans and executes actions on its own. That is what this is, so it stays a sideloaded build.

## Limits

Apps that block accessibility (most banking apps, DRM video, some games) cannot be read. Nothing inside another app's private storage. The screen has to be on and unlocked. HyperOS can still kill the service if Autostart is off.
