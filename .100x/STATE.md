# State

What the next run needs, not what the last one did. Keep this current at the end of every run.
Layout follows the 100x skill's own: .100x/STATE.md, .100x/must-not-break/<kind>.txt and
.100x/decisions.tsv, so a future 100x run reads what this run wrote. Its run loop, judge and
screenshots assume a web app it can start and photograph, which a native Android app is not, so none
of that is used here. The harness fails if this file is older than the last commit that changed the
app, or if it loses its Stage, its Next step or its risks.

Stage: a dialog the phone is showing no longer stops a run: the loop parks on it before the step does anything, looks once a second (Park.LOOK_MS), keeps the run alive, and carries on from the same step when the answer comes, with a five minute ceiling that says so in the chat. The three P0 rows verified on the device on 1.44.73/1.44.74 are recorded as passed. the grounded path is on. Questions go to gemini-2.5-flash-lite with the google_search tool, streamed,
with Google's search suggestions drawn unmodified under the live answer, and with a 45 second ceiling, real
steps and a Stop. Only the answer text is stored. Google's terms say a
grounded result may only be shown together with its search suggestions, up to five, unmodified, and this
app does not draw them yet, so Grounded.SUGGESTIONS_RENDERED is false and questions go down the dated
feed path (newest first, dates in the prompt, ten messages of history, no sentence cap, streaming on the
grounded call ready to use). The ChatGPT-style redesign is complete in code. At
1.44.56 (code 123) on feature/ui-chatgpt. The 100x layout is in place: .100x/STATE.md, .100x/must-not-break/
and .100x/decisions.tsv, held by test/StateDocTest.java and test/MustNotBreakTest.java. Nothing has been rendered: there is no device and no
screenshot round, so every visual item is NOT RUN.

The bubble's "On screen" line is the screen the run ended on (1.44.42). It printed the strongest change of the run,
from a step in the middle, and printed one row twice: "On screen: Add timer, Alarms, Alarms" on a phone that was on
the timers list counting down. Runner now takes the evidence from a fresh read at the end, Evidence.onScreen lists up
to three different rows that are on the screen now, and Report.distinct removes repeats. A model whose quota is gone
for the day is skipped for the rest of the run: a 429 with a retry delay of five minutes or more, from the
Retry-After header or the body's retryDelay, is logged once and never retried in that run. The drawer no longer
rebuilds its list on every journal line, which is why it could not be tapped during a run.

Credits, as the code stands and as he asked: Model settles on the provider's reported tokens whenever the
response carries usage (Credits.settle with source "provider", which releases the reservation and books the
actual), and books the estimate with a pending status only when nothing was reported
(Credits.settleUnknown). Credits.creditsForTokens is one credit per thousand tokens rounded up, so a small
answer and its estimate are both one credit, which is why the balance alone could not tell him. The answer
line and the journal now say which basis was used.

Device evidence, first real run (Pixel 6a, Android 16, v1.44.13): installs, launches, no crash. The four
wording and guidance fixes from that report are in.

The release audit started (1.44.56, no app change). reports/release-audit/ holds the deliverables for the master
execution prompt: 01-architecture.md (eight diagrams, each with the file and line it was read from) and
02-feature-inventory.md (feature, in code with evidence, on a phone with the build and the date, and nothing filled in
from source alone). README.md indexes the six and says which are not written yet. The inventory lists six gaps found
while reading: no Quick Settings tile in the source at all, sessionResumptionUpdate never read, no cursor path for
scroll/type/enter/open, a custom-layout notification still readable as "(no words in it)", the grounded path's
session-long latch, and no device evidence for landscape, theme, font scale, the Control API, approvals for
send/pay/delete or microphone audio.

The version is where the page is drawn, the grounded call walks models, and the chat answer is the list (1.44.56). The
version line was added in onCreate and build() calls rows.removeAllViews(), so it was wiped before the page appeared: the
tester scrolled the whole of Settings and found nothing. It is added in build() now. The grounded call used one hardcoded
model name, and a 404 from it was read as "live Google search is off from now on" for the session: it now walks
gemini-3.5-flash-lite, gemini-2.5-flash-lite and gemini-2.5-flash in turn, logs the HTTP status of every refusal, and only
turns live search off when every candidate has answered 404. The chat answer prompt now says the notification list is the
answer: every item, one per line, no merging, no dropping, the number of items must match the list, and Do Not Disturb
goes in the first sentence.

The notification path is named and both paths go through it (1.44.55). The question "what notifications are on my
phone" never runs a task: MainActivity.think builds the facts and appends NotifSvc.digest(6), which goes to Model.triage.
Every fix so far landed on dump(), which is the run's command, so the device saw nothing three times. digest() and dump()
are now one method, answerText(max, who), and the journal line says which caller asked and how many lines it handed over.
The chat answer path also now clears the live bubble and re-renders before showing the source, which is the "stuck on
Checking dates until Stop" fault: renderChat() returns early while a live answer exists, so the stored answer waited for
Stop.

The second opinion is not starved (1.44.55). Decider forced Math.max(1L, cost), so a free model was asked for as if it
cost money and the ledger refused it: every run carried on unverified and said "no credits for the second opinion" on a
fresh balance. SecondCost.microUsd keeps the price as it is, refuses an unknown one, and forces nothing up to a minimum.
Held by must-not-break/the-second-opinion-is-not-starved.txt (test/SecondCostTest.java).

Screen reading covers every window and keeps the top and bottom bands (1.44.55). The read used only
getRootInActiveWindow(), so the status bar, dialogs and the keyboard were invisible, and when the caps cut the walk the
top and bottom of the screen were the first things lost: on the owner's YouTube screenshot the search icon, the tab strip
under the status bar and the bottom navigation were the three things he could neither see nor press. The read now gathers
every window that is not this app's and not an overlay, and after a truncated walk it keeps the controls in the top and
bottom 15 per cent, journalling how many it kept.

The version is visible (1.44.55): at the top of Settings and in the journal's first line, because builds were only
distinguishable by hash.

The notification list is handed over as a numbered list and written to the journal (1.44.54). Answers kept being one
item short, and the two things missing were different each time, which is the shape of an answer that compresses rather
than a read that fails. The payload is now one numbered line per notification with the app and its own words, the exact
text handed to the model is written to the journal ("notifications: handing the model N line(s)"), and the prompt says the
list is the answer: every item, one per line, no merging, no dropping, no calling an item empty when its words are given.
Do Not Disturb is also read from the phone's own "paused by Do Not Disturb" notice in the shade, because on Android 16 it
is a mode and the interruption filter can read unknown while a mode is active; that notice is not counted as one of his
notifications.

The shade answer says when Do Not Disturb is hiding it, and reads a timer's own layout (1.44.53). Do Not Disturb was
on by default on the test image, so the shade reported "Notifications paused by Do Not Disturb" and hid everything: the
reader now reads the interruption filter (and zen_mode behind it) and says so at the top of the answer, because a
confident short list that omits what was asked about is worse than a short one that explains itself. A timer keeps its
words only in its own layout, so when the usual fields are empty the RemoteViews are inflated and their text read: the
answer called a notification "without text" while the shade showed "7 minutes" and a live countdown on it. A run's
finished notice now stays in the shade until he dismisses it, so a question asked after a run can include the app's own
notice. The wizard's screen step says the switch is in the accessibility list and that this button opens the list,
because the direct page needs the signature permission OPEN_ACCESSIBILITY_DETAILS_SETTINGS, which the app cannot hold
(the journal line naming that SecurityException is kept exactly as it was). Held by
must-not-break/the-shade-answer-explains-itself.txt (test/ShadeDndTest.java).

The shade answer includes this app's own notice and names the app (1.44.52). The reader dropped its own package, which
on that device was the only notification in the shade: the owner asking what is on his phone should hear about the one he
may need to stop. It is listed and marked "Freeslide (this app, its own run notice)", and the list is named by the app's
own label rather than the package, with a count line above it. The prompt says a timer, an alarm and a silenced alarm are
three different things, and that a list with no timer gets "there is no timer" rather than alarms described as one.

A plan line is not an unknown (1.44.52). A run that did exactly what it said read UNCERTAIN on every line: the quick
check was skipped for want of credits, and "plan set" fell through the outcome classifier to UNCERTAIN, so the card
showed UNCERTAIN 1 for a clean run. plan and note are SUCCESS now, the skip is written once per run instead of every
step, and prose with no verdict is still UNCERTAIN. Held by must-not-break/a-plan-is-not-an-unknown.txt
(test/PlanVerdictTest.java).

The wizard's switch page says why it fell back, and Save stays reachable (1.44.51). OPEN THE SWITCH landed on the
accessibility list again on 1.44.50 after working on 1.44.45, and the catch in openScreenDetail swallowed the reason, so
there was nothing to read. The detail intent is now resolved before it is started and the journal names the component
and either the page it opened or the exception that stopped it. In Settings the key box taking focus scrolls the page
until Save is above the keyboard: the key is long, the keyboard covered Save, and it only saved after he closed the
keyboard with system back.

The notification reader answers from the shade now, and a finish is not uncertain (1.44.50). The run's notifications
command returned the list seeded at connect, not the shade, so the same answer came back with a timer running and after
it was deleted; dump() now reads live() like the digest does. "done" and "fail" fell through the outcome classifier to
UNCERTAIN, so a clean finish reported "done ... UNCERTAIN" and every action line said COMPLETED UNCERTAIN; a finish is
SUCCESS or FAILED now. A card for a run that has ended no longer offers PAUSE and STOP. Held by
must-not-break/a-finish-is-not-uncertain.txt (test/OutcomeFinishTest.java) and the-shade-is-read-now.txt.

Live voice sends its setup in the shape the server accepts (1.44.49). The owner's phone answered the first frame with
"Invalid JSON payload received. Unknown name speechConfig at 'setup': Cannot find field" and the session stopped before
any audio. The current BidiGenerateContentSetup has no speechConfig of its own (model, generationConfig,
systemInstruction, tools, realtimeInputConfig, sessionResumption, contextWindowCompression, inputAudioTranscription,
outputAudioTranscription, proactivity, historyConfig, labels: ai.google.dev/api/live, read 31 Dec 2026), so the language
pin and the voice now travel inside generationConfig, pinned to en-US. The model stays models/gemini-live-1, which the
Live overview lists as the stable Live model on BidiGenerateContent. The voice prompt said "Speak his language" and
"Answer in English and nothing else" in the same instruction, so the room decided the answer; the first line is gone and
the instruction is English only. Held by must-not-break/live-setup-shape.txt (test/LiveSetupTest.java).

A named timer is asked of the system (1.44.48). Clock's keypad puts the digits in the seconds column, so a run asked
for 7 minutes set "Timer for 7 seconds" and the screen looked right. When the goal names a timer with a duration, the app
asks the system Clock for it with SET_TIMER, EXTRA_SKIP_UI false so the Clock screen comes up and the run reads the
countdown back, and the done check still compares that number with the duration. An alarm, a stopwatch or a timer with no
number is not this path, and a failed intent falls through to the screen path: it is never a success on its own. The
manifest carries com.android.alarm.permission.SET_ALARM. Held by must-not-break/a-timer-comes-from-the-system.txt
(test/ClockTimerTest.java).

Android's own question no longer eats the budget (1.44.48). "Let app always run in background?" held a run for ninety
seconds and it started with five steps left. The wait happens before the step is counted, nothing is pressed on the
owner's behalf, and if it is still up after three minutes the task says so in plain words and stops instead of failing
as if the agent had gone wrong.

The notification list is the shade as it is now (1.44.47), held by must-not-break/the-shade-is-read-now.txt (test/ShadeNowTest.java). It was whatever the listener had collected since it
connected, so a timer that was already running was invisible, a dismissed notification stayed in it, and any
notification with no title and no text was dropped, which is what a custom timer layout looks like. The list is read
from getActiveNotifications() at the moment of the question, dismissed ones leave, and a notification with no words is
listed as "(no words in it)" instead of vanishing.

A duration is compared, not counted as present (1.44.46). Report.check only asked that the answer carried a value, so a
run asked for 7 minutes passed with 8 minutes 13 seconds on the screen, and another passed with 7 seconds. Timers reads
the duration the goal names and the countdown the screen shows, and refuses when the screen is above what was asked or
below it by more than the run has already taken. Held by must-not-break/a-duration-is-compared.txt (test/TimersTest.java).

A named duration is pressed as keys (1.44.46). Clock's timer is a keypad of digit buttons, not a text field, so
nothing written into it lands: the tester watched "Timer for 0 seconds" for seventy seconds with no timer started. The
new command "keys 700" finds the button for each digit in the element list and presses them in order, then reads the
screen back and says what changed, and refuses out loud when the screen has no key for a digit rather than pressing
something else. The prompt now says to press keys rather than type a duration, and to read the number back before
Start. Held by must-not-break/a-number-is-pressed-as-keys.txt (test/KeypadTest.java).

The wizard opens the screen control switch itself (1.44.45). OPEN THE SWITCH on the "Let it see the screen" step
landed on a page that was not the accessibility list, so screen control had to be granted by hand. It now opens the
detail page for Freeslide's own screen control, which is the switch the button names, and journals that it did. The stop
bubble says "You stopped it, so nothing else ran." with a capital, like every other bubble. And a step that reports
success while the screen does not change at all now writes one journal line with the front app and the count, because
the Clock keypad stall (typing a duration rather than pressing a preset) died on that guard with nothing in the journal
saying what had been pressed.

The kept stop button is never added twice (1.44.44). 1.44.43 kept the card's two buttons so a tap could not be lost,
and then added a kept button to a fresh row while it still belonged to the old one: "The specified child already has a
parent", fatal on every resume, so the app would not open at all after a kill. The row is kept with its buttons and taken
out of its old parent before it is added again. Held by must-not-break/a-kept-view-cannot-be-added-twice.txt
(test/CardRowTest.java).

A note that cannot be read never stops the app opening (1.44.44). 1.44.43 died on every relaunch after a mid-run
kill: Android showed "Freeslide keeps stopping" and the app would not open, so the interrupted card, RESUME and STOP
were all unreachable. The recovery work now runs inside a guard, and if it throws the note is set aside, the journal
carries the class and the whole trace, and the app comes up idle. The task card is drawn inside the same kind of guard.
This makes the app open whatever the note says; it does not yet name the fault, which is why the journal line is the
thing to read on the next kill. Held by must-not-break/a-note-cannot-stop-the-app-opening.txt (test/RecoveryGuardTest.java).

NEXT on the key step warns (1.44.43). It walked past the only thing that makes the app work with nothing said, so a
first run could end with no key and no warning. It now says, in a toast on that page, that Freeslide cannot answer or
act until a model key is in Settings under MODEL AND BILLING, and still moves on: a warning, not a block, because
someone may want to look around first. A clean install still opens on the chat with the setup banner; the owner chose
that over putting the wizard in front of the chat.

A run killed in its first seconds is recoverable (1.44.43). The note went down when the service started, which was
after the permission check: a kill at nine seconds left only the owner's message, no card and no note, while a kill at
twenty-two seconds came back as a live run. The note is now written the moment he sends, before anything else runs, so
the earliest kill has something to recover. The wizard's key landing scrolls the page to the key box first and focuses
the field after, because focusing first raised the keyboard and left the page under the keys.

STOP ends the run from any state (1.44.43). A run was force-stopped at 18:59:55, the app reopened, and the card came
back "RUNNING" with PAUSE and STOP: taps on STOP did nothing and the run carried on. Two causes, both fixed. The task
card was rebuilt on every journal line and made new Button objects each time, so a tap landed DOWN on a button that
was gone before UP: the two buttons are now made once and only relabelled. And the stop is taken in the card itself as
well as in the service, clears the recovery note, and sets STOPPED whatever the card came back in, so it cannot depend
on a worker that may not exist. A card that says running with no run behind it is no longer treated as a live run.
Held by must-not-break/stop-is-dead-on-a-restored-card.txt (test/StopFromAnyStateTest.java).

The drawer's second way in is a swipe anywhere in the chat (1.44.43). The left edge is Android 16's Back gesture, so
the edge swipe of 1.44.42 never reached the app: three swipes from x=2 to 400, 700 and 800 moved nothing. A sideways
swipe of at least 96 dp anywhere in the body of the chat opens the drawer, and a vertical scroll stays a scroll. The
menu button stays where it is. A duration the owner asked for is typed as he said it: the system prompt now says the
status bar clock is the time of day, never a duration, because a run asked for 7 minutes typed the time it read there
and set 8 minutes 13 seconds.

The drawer is reachable when the corner is covered (1.44.42). A heads-up notification sits over the menu button:
a Clock alarm at 6:40 covered it and the drawer could not be opened until the alarm was stopped. A swipe from the left
edge of the chat body opens the drawer, and a swipe left closes it, so the journal is readable whatever is drawn over
the top bar. The drawer also stopped rebuilding its list on every journal line, which is why taps on it were lost
during a run. Held by must-not-break/menu-under-a-heads-up.txt (test/EdgeSwipeTest.java).

The element list reaches preset chips (1.44.42). Clock's timer screen put the 1m/5m/10m/15m chips and Start below
twelve levels of containers, so they were never numbered: the journal line "tap 402 760" was the model pressing a
point it read off the screenshot, which is luck rather than a mechanism. MAX_DEPTH is eighteen and MAX_ELEMENTS is
one hundred and sixty, and a list that stops early says so in the observation and the journal, so a partial screen
is never read as the whole one. Held by must-not-break/screen-list-cut-short.txt (test/EvidenceScreenTest.java). must-not-break/run-observes-itself.txt holds the self-capture rule.

The run never observes itself (1.44.41). Held by must-not-break/run-observes-itself.txt (test/SendBackTest.java). Windows.pick leaves this app's own windows out, so on a screen that was
ours the front app read "unknown" and the screenshot showed the run its own chat: steps 2, 4, 5 and 5 of one run
were "open com.google.android.deskclock" on a phone that was already in Clock, and two frames a minute apart showed
this app's chat with the keyboard up. Now Screen.ownInFront() asks the same window list whether this app is in
front, the capture leaves for the last app that was not ours and captures again, and if it cannot leave, the
observation is refused out loud instead of counted. Every step writes "front: <app> at step N" to the journal, and
our own screen coming back between steps sends the run back to where it was working, three times at most. The chat
field never takes focus mid-run (the voice path is guarded by !Runner.running), and a busy model no longer holds the
chain: a retry wait is capped at two seconds because the chain has other models to try.

Outside audit (1.44.14, 475d50f) applied: three Activities were undeclared and now are, with a harness
guard (evidence in .100x/must-not-break/manifest-activities.txt); the Control API now passes Safety for
tap, press, long, type, enter, swipe, drag and key, so a send or a press in a chat app is refused over
HTTP; and a task only the quick check calls finished now ends FAILED with "could not verify".

Keyed device run (1.44.16, real key): three fixed and one open. Fixed: the tier is asked in the wizard and
offered as one tap in the chat instead of a dead end; the credit line names the model and the basis under a
direct answer as well as a searched one; the mic shows a stop icon and the field has a clear control; an
unknown app in front is a wait, not a hard failure, and the foreground line is written once a minute.
Fixed since: the task report's "On screen:" line now quotes the row that answered. Evidence.pick looks for
the longest on-screen label whose own words appear in the answer and falls back to the screen change only
when no row matches, so an Android version answer quotes the Android version row, not the IMEI row.

Fixed since: the one-tap tier was never on a fresh install's screen. It lived inside the setup button,
whose label and listener belong to screen control, so the card said "Turn on" and the button opened the
accessibility page; the chat then sent the owner to Settings. HomeCard.askTier decides the question and
the card carries its own Free and Paid buttons, with a test that fails if the card loses them.
Fixed since: a working "open com.android.settings" logged FAILED, because Gate.stillNotThere called a
window the phone named but could not place a hard stop; every unknown front is a wait now, and the open
looks again for a second and a half before it reports anything.
Fixed since: a run killed with the process left no trace. The checkpoint on disk is read at startup and
the chat says "Interrupted", the card says where it stopped, and Resume or Stop is the one choice left.
Fixed since: the Quick Settings tile was declared but nameless in the shade ("Voice") and nothing asked
Android to add it. It is "Freeslide voice" now and Settings has one button that asks Android to add it.

Fixed since: the cursor was never drawn. Cursor.java built its window from the application context, and a
TYPE_ACCESSIBILITY_OVERLAY window can only be added by the accessibility service, so addView threw, the
throw was caught, and the only trace was a journal line. The window manager is read from Screen.I when it
is needed; test/CursorLayerTest.java fails if the layer goes back to an application context.

Fixed since: the approval arrived in machine words, in the shade and nowhere else a person would look.
Ask.question turns the gate's reason into a sentence ("Delete this? The control says "Delete".") with no
list index, widget class, id or coordinate in it, and the raw line goes to the journal only. The same words
go to the bar, the card and the notification, so the three agree. test/AskTest.java.

Fixed since: the pointer was still invisible on 1.44.20. Two causes, both closed. The layer was added from
whatever thread first asked for it, which is the agent thread, and a window cannot be added from a thread
with no looper: every window call is on the main thread now, and the journal says "cursor: the pointer layer
is up" or why it could not be. And the pointer was drawn only for the 220 ms approach, so bursts of
screenshots missed it: it now stays at the point for 1400 ms after the action, with a dot at the point and a
larger arrow, and the layer comes down after that instead of staying forever.
Fixed since: the ask has a layer of its own, centered over whatever app is in front, and the app shows the
same question with Allow once and Deny so tapping the notification lands on it. Overlay.answerAsk answers
the waiting question from either surface.
Fixed since: reading notifications is asked once in the wizard (its own page, after the notification
permission), not left as a Settings row.

Fixed since: a Deny ended the run as a bare "failed" chip, which reads as a crash. Ask.refused turns the
question into the sentence the chat gets instead ("Stopped: you said no, so nothing was deleted."), Actions
records the no, and Runner ends the run STOPPED with that sentence.
Fixed since: Android's "Let app always run in background?" question dropped over the screen mid-task and the
run waited on it. Prompt.background recognises it, the bar says it is the person's question to answer, and
the run waits up to 30s instead of pressing on it; the wizard's background step is where it belongs.
Fixed since: the Logs box could not be scrolled and Copy log pasted a truncated run. The log sits in its own
ScrollView, the text is selectable, and Copy log copies the whole run and says how many characters it took.
Fixed since: the shade showed only the first 60 characters of the question; the notification carries the
whole sentence as its big text now.

Fixed since: a question could outlive its run. Overlay.hide, which every stopped run calls, now clears the
question, takes its layer down and releases a blocked wait; a no is cleared at the start of every run and
only turns the run into a stop when the run did not finish its job. A stuck ask would have blocked every
later task and looked like the app being slow.

Fixed since: the notification access row was set once in onCreate and never read again, so a real grant
still showed "Notifications: off". It is read in onResume now, which is the moment the screen comes back from
Android's own list.
Instrumented since: recovery after a force-stop showed nothing and could not be told from recovery never being
wired. Every way of finding nothing now writes a journal line (no note on the disk, a run going now, a note
with no goal, a note from an earlier day), so the next round's journal names the reason instead of guessing.

Fixed since: the billing card said "allowlisted models cost nothing" beside a balance that fell 108 over
free-tier answers. Prices.tierLine owns the words now: allowlisted models cost no money, and credits are this
phone's daily allowance, spent per answer. The counter is unchanged.
Fixed since: a failed call charged 2 credits on an estimate. Credits.chargeable decides that a turn the owner
did not get costs nothing, the reservation is refunded, and the ledger says "0 credits, because the call did
not go through". The estimate line stays for turns that answer and report no usage.

Fixed since: the live call answered in Polish to a person who never chose Polish. Language pins the call to
the phone's own language, sends it as the speech language and says it in words to the model, and it changes
only when the owner asks in that call.
Fixed since: the call screen printed LISTENING as a heading and "Listening." as the first line under it.

Fixed since: the floating bar covered the first line of the call transcript. The call screen puts it away for
as long as it is up and brings it back when it closes; a muted bar cannot be re-added by a status line.
Fixed since: Settings showed a raw credit-ledger dump with file paths to everyone. It sits behind diagnostics
now: seven taps on the version line turn diagnostics on, a row in that section turns it off, and the state
persists.

Fixed since: the task card was defined and never called, so the interrupted bubble promised Resume and Stop
and neither was on the screen. render() draws it now.
Fixed since: the interrupted bubble printed the app's own record into a sentence a person reads (step id, task
id, a cut-off goal). Interrupted.plain keeps the words it was doing and drops the ids.
Fixed since: the no reached the log but not the chat, because the model's closing line won. When the owner says
no, the chat gets the sentence, with what the control said.
Instrumented since: every notifications answer writes how many notifications the listener has seen since the
process started, so the next round says in one line whether the listener is alive or the query is wrong.

Fixed since: Allow once cleared the ask and nothing ran. Answering in the app means leaving the app the
question was about, so the approval's own screen check failed and came back as "the approval expired"; the run
then stalled with the phone idle. A different front is no longer a refusal: nothing is pressed, the run is told
in plain words, and it reads the screen and issues the command again if it still needs doing. Every hop is
journaled: the ask raised and on which app, the answer and what is in front when it comes back, and which
surface answered.
Fixed since: a mid-run model switch said "had no allowance left today", which reads as the owner's credits
being gone. It names both possible budgets, and the switch is said once in the chat, because a slower model is
why a run wanders.

Fixed since: answering Allow once in the chat cost a second step. The approval now covers that one command in
that one app: the app goes back to the app the question was about itself, checks the control is still the same
one, and carries the command out, without asking again. If it cannot go back, or the control is gone, it says so
and presses nothing.
Fixed since: the live call answered room speech as a question. Turn.RULE tells the model to answer only what was
meant for it, to finish its own reply whatever the room does, and never to change language; Turn.notForMe gives
the transcript the "heard: ... - not for me" line.
Fixed since: END CALL left the person nowhere. It goes back to the chat with the call closed and the microphone
off.

Fixed since: the live call's reply died at the first sound in the room. The microphone kept streaming while
the app was speaking, and the server took that as an interruption. Input heard while it talks is held now and
handed over when the reply finishes, so the app hears everything and does not interrupt itself; a stop throws
the held input away. Barge-in is off until the owner can be told from the room reliably.

Fixed since: a voice the call heard and did not answer left no trace, so a person could not tell "listening and
not for me" from "stuck". The turn now writes which kind of silence it was: "heard: ... - not for me" for room
speech, "heard: ... - no answer came back" when the words looked meant for it and nothing came back.

Fixed since: the Logs card clipped at its edge and would not scroll, because a fixed-height ScrollView sat
inside the page's own ScrollView. The log is one unbounded TextView on the page now, so the page scrolls and
every line is in the accessibility tree.
Fixed since: package names reached the person ("open com.google.android.deskclock", "DONE ·
com.google.android.apps.nexuslauncher"). AppNames turns a package into a name, Apps asks the phone for the app's
own label, and the bubble and the task card use them.
Fixed since: the notifications answer reported the app's own progress notices. NotifSvc drops anything posted by
this package.
Fixed since: the done card read "done: ... SUCCESS 4, UNCERTAIN 11, FAILED 3". The sentence is what the
person reads now; the counts stay in the log.
Fixed since: saving a key reset the billing tier to Unknown and sent the owner back to a question he had already
answered. The declaration is kept across a key save.

Fixed since: the instructions let a run wander. "A different app that does the same job" was the fifth of six
equal ways, with nothing saying to stay in the app the task names, which is how a timer task went to Chrome and
the app drawer. The instructions now say the named app is where the work happens, the browser is not a way to
learn how to use an app, and a different app is only for a job the named app cannot do at all.
Narrowed since: the tier is kept across a key save only when the key itself is the same one the declaration was
made for; a different key asks again, because that is the money case.
Fixed since: a run killed in its first second left nothing at all. The note goes down when the run starts, before
the first action, so the interrupted card always has something to show.
Fixed since: Android's background question is noticed by the run itself, not only when an action runs, because it
can arrive before the first action and then the run looks stuck.

Fixed since: the first command after an answered ask was refused by the old expiry check, and only the
re-issue got through, which put a "denied" in the log of a run that was approved. When the app and the control are
the ones the question named, the answer stands and nothing expires it.
Fixed since: a run killed in its first second still left nothing. The note is written when the service is asked to
start the run, before the worker exists, and the journal says so; recovery also prints the note's age and goal
length, so the next round can see which branch it took.

Fixed since: the notification reader answered "there are no new notifications" with a Clock timer live on the
lock screen. It only knew what had been posted since it started listening; it reads the shade when it connects
now, so what is there already is counted, and the journal says how many.
Fixed since: the model was asked to press a button the list showed without a name. The instructions now say an
unnamed button appears with its resource id, and that an id with add, fab or plus in it is the control that
creates a new one.

Fixed since: a run that ended in its first seconds without the owner stopping it cleared its note, so the only
trace of it went with it. The note is kept in that case, with a journal line, and recovery says "the last run
stopped before its first step" for a note with no steps instead of pretending the app was closed mid-task.

Fixed since: the interrupted bubble carried the machine's words after the sentence ("COMPLETED UNCERTAIN
[verification] verified by observation #7: ..."). Interrupted.plain keeps the sentence and drops the verdict, the
bracket tag and the observation number.
Fixed since: after STOP on an interrupted run the chat kept the guard's text. The line about the owner's stop goes
to the run's own chat now and says he stopped it.
Tried since: a run starts on the strongest allowlisted model instead of the lite one (Routing.runChain), because
the lite model could not find the plus button in Clock. The rest of the chain stays behind it, a paid tier keeps
the owner's own order, and the journal names the model the run is on.

Fixed since: a 503 from the strongest model dropped the run straight to the weakest. The chain walks by strength
now: every allowlisted model that is not a lite one is tried before any lite one, and the journal names each
refusal, so the round can see which models answer.
Fixed since: the run went looking for an add button on a screen that already showed preset chips and Start. The
instructions say the screen in front of it is the truth and a named control that does the job is used rather than
one it expects the app to have, with the Clock Timers case named.
Fixed since: navigation was escalated to an approval card. Pressing the phone's Home/Back/Recents buttons is navigation
whichever way it is sent, so Safety classifies those labels (and their Arabic) as FREE before any ask branch, and
bookkeeping commands (plan, note, say, observe, apps, notifications, read) are never gated at all - a "plan" line was
being treated as an action, which sent the phone home and then raised a card for it. Stopping is no longer a denial: the
card's answer is three-way (allow, deny, stopped) and a stop ends the run as STOPPED with "stopped by the owner while the
question was up". A long reason can no longer become the card's body. The task path asks the
billing tier before it runs, so a working key with no declared tier no longer ends a task with the Settings sentence.
test/NavClassificationTest.java covers all of it.
Fixed since: a home press was refused and then asked about, with the refusal sentence as the card's body. The gate's answer
has exactly two shapes ("hard:" a refusal, "confirm:" a question) and the auto-home branch returned a bare sentence, which
fell through to the question branch. It returns "hard:" now. test/GateAnswerShapeTest.java covers the shapes and the branch.
Fixed since: a consent dialog that appeared while the run was inside a model call was invisible, and the card said running.
The dispatcher now asks permissionInFront before it presses anything and records the state, and a parked run polls the same
check once a second instead of waiting for an event.
Fixed since: "there is no note on the disk" could not be told apart from a note a finished run had already cleared, so every
action now journals "checkpoint: in flight <action> at step N" when the note is written. Screen control coming back off after
a relaunch is said in the chat as well as on the setup screen, and the goal is kept.
Fixed since: a run parked on a checkpoint sat behind a system dialog for minutes with nothing said, because no screen was
read until the run started stepping. The dialog check is now one method, permissionInFront, called from every observation
AND from the checkpoint pickup right after the fresh read, so a dialog that is up while a run is parked is named at once
and the run goes to waiting. test/DialogAtPickupTest.java covers it.
Fixed since: the chat's chip carried another chat's state: a new chat showed "done" and then "stopped" from the chat before
it, with nothing run in it. The chip now reads the run's own chat id against the chat on screen and falls back to idle, so a
surface cannot describe a run that is not its own. test/ChipScopeTest.java covers it.
Fixed since: the background dialog was still not named. The window event missed both dialogs, so the run now also enumerates
TYPE_SYSTEM windows and reads the first that is not ours, independent of events. This is the patch that was held out of the
previous build, landed with the investigation rather than before it.
Fixed since: "done" was gated. On 1.44.70 rep 3 the model reached the launcher, said done, and the app sent the phone home
and raised an approval card for it, blocking the run. done, fail and stop are statements, not actions, and are bookkeeping
now: never gated, never a card, never routed through the own-screen refusal.
Fixed since: a stop while a card was pending still read as a denial. The decision now treats Runner.stopped() as a stop
whatever the card answered, and the journal prints "stopped" rather than "deny".
Fixed since: the connection test was refused while the tier was Unknown, which is the exact first-run wall the owner asked
to remove. Model.test sets a flag that makes a model eligible regardless of tier for that one call, cleared in a finally;
nothing else reads it, so no other request is let through. test/DoneNotGatedTest.java covers all three.
Fixed since: a screen with no elements at all dead-ended, because a vision proposal had to resolve to a named element.
Grid gives the 0 to 1000 grid for that one case and fences it in code: usable only when the element list is empty, never
over a number, and a written reason of at least a dozen characters is required. The press becomes the same tap every other
action uses, so the safety groups are untouched, and it is journalled as "coordinate-fallback: grid x,y -> px".
Fixed since: the fingerprint cannot see a spinner, a video or a canvas. Screen computes a 64 sample grey thumbnail on every
capture and journals "pixels: moved N% since the last picture". It is a signal for a fresh frame and never a proof: nothing
in Outcome reads it, and a test asserts that.
Fixed since: a resumed run now reads the screen again before it does anything, and an action that was in flight is never
replayed by itself: it is put back as unknown-pending, so a repeat is asked about. The 12 hour expiry and the no-screen-text
rule are unchanged.
Fixed since: the approval shortcut in Actions stood on "the app and the control match" alone, so an approval could be
reused on a screen that had moved and on a task that had changed. It now also requires Approval.valid with the stamped
fingerprint, the task and the 60 second limit, and says in the journal when the screen or the task moved instead.
test/ApprovalShortcutTest.java covers the four cases.
Fixed since: the approval card journalled a position in a different space from the one the app's taps use, which sent the
tester to the wrong place on the screen. Both the card and its Allow button are now logged in screen coordinates. The card
stays finger-only: it is an accessibility overlay window, its buttons carry no id and no description, and every automated
path goes through the gate or Safety before it could press anything, so an approval cannot be answered by the agent, Live,
the Control API or the relay. test/ApprovalFingerOnlyTest.java covers that. Send, pay and delete approvals are therefore a
human test, which is the honest limitation.
Fixed since: the surfaces could disagree about what a run was doing. AgentState.surface is the one line the notification,
the call screen and the run card show, and the notification's plain and rich forms read AgentState.label(Journal.agent)
rather than the words "working" or "step N". The call screen shows the run's state whenever the run is not autonomous, so a
call cannot say "Listening" while the run waits on a permission. test/SurfaceLabelTest.java covers the labels and the
three surfaces.
Fixed since: a resumed run never left FreeSlide. The gate refuses every action when the phone will not name the app in
front ("no application window answered yet"), and the way out only existed for our own screen, so a resumed run was
refused on every step for four minutes. Nav.unpressableRefusal covers both, Screen.unpressableStable requires the same
kind twice 150 ms apart, and the model is told the phone would not name the app and has gone home. NavTest 26 checks.
Fixed since: a system dialog was never read, so a run could sit behind one for a minute saying nothing. The service
already declared flagRetrieveInteractiveWindows and getWindows() was already called, so the flag was not the cause: the
dialog is its own window and the active window stayed FreeSlide's or the launcher's, so no read ever saw it. Screen now
notes every TYPE_WINDOW_STATE_CHANGED that is not ours, reads that window's own tree from the event source, and keeps its
title and buttons; Permission.fromWindow classifies by the window's owner (systemui, permissioncontroller, android) and
its own words, which works on an Arabic screen. Runner asks for that dialog before it falls back to the element list, and
clears it once it is gone. test/DialogWindowTest.java covers the owners and the config.
Fixed since: the log could not be read past one screenful on a device. Logs has Older and Newer, one page of 30 lines at
a time with "page N of M" said in the text, and the export journals the MediaStore URI the system actually returned as
well as the human path.
Fixed since: the run had no single authoritative state, which is how a card could say "working" while the run was blocked
on a dialog. AgentState holds the owner's four states (AUTONOMOUS, APPROVAL_REQUIRED, WAITING_FOR_SYSTEM_OR_USER,
VERIFIED_COMPLETE) with an explicit transition table, a live axis (IDLE, CONNECTING, CONNECTED, RECONNECTING,
DISCONNECTED, FAILED), a session-token rule so a replaced connection's callback cannot mutate a live one
(AgentState.callbackApplies, the socket guard generalised), and mayComplete(freshObservation, outcomeVerified) so a run is
never done because a gesture was sent. Journal.agent is the one field every surface reads and Actions refuses to dispatch
unless mayDispatch. Every transition is logged with state, event, reason, task and evidence. test/AgentStateTest (31
checks) and test/StateIntegrityTest (23 checks) cover the transitions, the invalid ones, the three reproduced mismatches
and the live cases.
Fixed since: a permission dialog was not a state the run could be in. Permission.name recognises the screen-capture
consent prompt and phone permission prompts, the run goes to WAITING with the permission named in plain words, every
action is refused while it is up ("Do not press Allow or Deny"), and after Permission.GIVE_UP_AFTER (3) looks the run
stops with a sentence instead of waiting for a grant that is not coming. It is evaluated on every observation, not only
on a picked-up run.
Fixed since: a launch was reported done while the screen stayed on Settings. Screen.openApp now proves each attempt with
a fresh read of what is in front, allows one more attempt, and then says plainly that the app did not come forward.
Fixed since: a fresh install with no billing tier answered a question with "Nothing was sent. Open Settings, find
Billing tier" and looked like it had done nothing. The question is now asked in the chat as two buttons ("My key is
Free" / "My key is Paid"), and the request he made carries on from the tap. The safe default is unchanged: nothing is
sent before the tap. test/TierAskTest.java covers it.
Fixed since: a run stalled for three minutes behind Android's "Let app always run in background?" dialog with nothing on
screen saying why. A new dialog now sets the run to WAITING with "Android is asking: <dialog>. Answer it and the run
carries on.", once per dialog, and the run goes back to RUNNING when it clears. test/DialogStallTest.java covers it.
Fixed since: a live session ended when the connection dropped three seconds after a successful resume, because the
reader's SocketException was treated as the session ending. Drop.transport/resume answer a transport failure with the
same resume the stall watchdog uses, within the same bound of two per call; a close with a reason still ends the call.
Fixed since: the log could not be read in full on a device (one screenful, and a clipboard nothing can read back), so
no long run could be verified. Logs has an Export log button: LogExport writes every kept line to
Download/Freeslide/freeslide-log-<time>.txt with a header naming the build, and journals the path.
Fixed since: the auto-home that answers the navigation deadlock is gated so it cannot yank the owner out of an app:
Screen.ownScreenStable reads the windows twice 150 ms apart and both must be ours, and Nav.SETTLE_MS (800 ms) keeps it
from acting in the moment after an action, when a transition can still report this app. A reading that is not stable
returns the ordinary refusal and moves nothing.
Fixed since: the navigation deadlock on the owner's phone. From this app's own screen the gate allowed only open, home
and key home, so back and recents were refused with "hard:this is Freeslide's own screen...", and every tap or press was
refused with the same sentence - including a tap on the phone's own Home button, which is listed in the tree. A live
voice model that tried the nav bar got the same refusal every step and gave up. Gate.isEscape now allows back, recents
and app_switch, and Nav.shouldGoHome makes a refusal about our own screen a way out: the app sends the phone home
itself, writes "nav: ..." to the journal, and tells the model it went home. test/NavTest.java covers both.
Fixed since: the grounded walk stopped at its first candidate. On a device gemini-3.5-flash-lite answered 429 and the
app fell back to web search with two working models never asked, because only a 404 advanced the walk. Grounded.after
now moves on for a 404, a 429, no response and a 5xx, and stops for a 400 or 403 (the request is wrong, so asking
another model only spends allowance). The loop is in Model.grounded and each attempt is journalled.
test/GroundedWalkTest.java fails if the walk stops early again.
Fixed since: an empty write-up said nothing anywhere. Model.lastAnswerNote records the chain and the status, and the
chat writes it to the journal as "answer: ...", so the James Webb row has a reason next time.
Fixed since: the cursor drew nothing for scroll, type, enter or open, so on the owner's frame "scroll down" showed no
pointer at all. Places.path gives scroll a finger line through the middle of the screen in the direction the finger
travels, points type and enter at the control when the action names one, and stretches any line shorter than
Places.MIN_TRAVEL so it can be seen. An action with no place on the screen (open, key, wait, done) shows a dot in the
middle with its own label instead of nothing. test/PlacesTest.java fails if any of those decisions goes.
Fixed since: a resume closed the old socket and opened a new one, and the old socket's close callback was then
obeyed as if it were the live session dropping. It called stop(), which set the socket field to null while the
new socket was still opening, so the setup send threw NullPointerException at Live.java:282 and the whole call
ended. That is what killed live voice the moment another app came to the front. Sockets.current(sock, ws) now
gates every callback and the setup send on the socket still being the live one, and a failed resume no longer
ends the call: the session only ends when no open socket is left. test/SocketsTest.java fails if the guard goes.

1.45.2: done is refused while Clock still shows the setup sheet. The spaced digits Clock writes ("00 07 00") are now read as a duration, and a screen with a Start button and no countdown row is refused with "press Start, then read the countdown back". A system window that only mentions a screen is no longer called a screen sharing dialog, and a systemui window with no dialog class and no allow/deny button is no longer called a decision.

1.45.3: the done check only accepts the countdown of a timer started a moment ago (the run's whole elapsed time is no longer slack, so an older timer of the same length cannot answer for it), an expired countdown is refused by name, and Permission.name only reads capture words from a system window, so a file list can no longer be called a screen sharing dialog.

1.45.4: a press while a delete confirmation is in front is asked about whatever the pressed control says, and even when it has no words: the confirmation is read from the window event and from the reading in hand. A way out (Cancel, Keep, Back) is still navigation. This closes the bypass where Files' "Delete 1 file permanently?" was answered with no card.

1.45.5: the delete confirmation is read from the reading only when a quoted title asks to delete and a way out sits beside it, so Clock's setup screen can no longer raise the card on an ordinary digit press; the prompt no longer says the 1m/5m/10m/15m chips are the whole job (that line sent a 7 minute goal to the 5m chip), and it now says the app's own card answers deletes, so never ask in the chat before pressing.

1.45.6: a model that asks the provider for a long wait (five minutes or more) is skipped for the rest of the run before it is called merely busy, so a 429 with a nineteen hour delay cannot be asked again; a keypad key is recognised by its number as well as by the word digit, and the minutes column is read back after the press and pressed again when the press did not take.

1.45.7: a say that asks for confirmation presses the screen's one destructive control instead, so the app's card answers instead of the chat; the minutes column is pressed before any press on a timer screen of a minutes goal, not only before a digit; and Android's background question is only believed when a system window is in front, so the app's own status line can no longer stop a run.

1.45.8: a preset that names a length the goal did not ask for is refused instead of pressed (the 15:58 run started a 5 minute timer on a 7 minute goal); an unanswered card is journalled as no answer in 120s and never as a denial; and the timer column read-back uses the marker the tree actually writes, journals what it saw and never presses twice on an empty read, because Clock does not carry the active column.

1.45.9: the card has a second way to answer it. The session notice now carries Allow once and Deny while a card is up, wired to the same answer, so a card whose accessibility window refuses injected taps can still be answered from the shade. A run also stops at the step boundary with a plain sentence when screen control goes off under it, instead of pressing a screen it cannot touch.

1.45.10: a card never outlives screen control. When the accessibility service goes (onDestroy or onUnbind) the card is taken away and the notice says where the question can still be answered, and Stop is now offered in the notice at every level, so a run can always be ended and a question always answered in the app even with the overlay gone.

1.45.11: a question ends with the run when screen control stays off. Two seconds of grace first, because Android hands the service back by itself often enough; after that the card is taken away, the wait is released with its own answer code and the run stops with the app's own sentence. A card with screen control on and an owner who has not answered still gets the full 120 seconds.

1.45.12: the bar's own Allow once and Deny are wired. The question was drawn in the bar as well as in its own window, and the bar's copy of the two buttons had no click listener at all: STOP in the same bar worked, which is what proved the window and the input path were fine and the buttons were dead.

1.45.13: a card cannot outlive the app's ability to read the screen. A watchdog runs while the card waits (three misses two seconds apart) because a run parked in WAITING_APPROVAL never reaches a step boundary and Android can disable the service without destroying it. The card's own window is also NOT_TOUCH_MODAL now, so taps meant for the app underneath are not swallowed.

1.45.14: opening the app while a question waits takes the overlay question away, so the app's own Allow once and Deny are the buttons that get the tap. The question is not lost: it is still waiting and the app draws it with the same two answers. The bar's own pair were wired in 1.45.12, and the question window is NOT_TOUCH_MODAL as of 1.45.13.

1.45.15: Start is refused when the display does not read the length the owner asked for. The run at 17:48 read "Timer for 7 seconds" and started it on a 7 minute goal; the display is now read before the button that starts a timer, and a mismatch is a hard refusal naming both lengths.

1.45.16: the pending question is a row in the chat list with the app's own Allow once and Deny, inside the scrollable list so no overlay can be drawn over it, and the root-level card that spilled above the toolbar is gone. This is the answer route that survives screen control being off.

1.45.17: the hand timer sequence reads the display before Start. If Clock shows a length other than the one asked for, the digits are cleared, the minutes column and the digits are entered once more, and if the display still disagrees Start is not pressed and the sequence reports failure instead of starting a timer nobody asked for.

1.45.18: a question waiting while the app is in front is not a screen that cannot be read. The watchdog ignores misses while the app is open or in front, so the chat row it stepped aside for survives long enough to be answered, and a question that does end with the app in front says so instead of claiming screen control went off.

Next step: answering the question from the chat row on a screen, then the seven minute timer with the display read-back.
device round with YouTube in front. The matrix round on a phone is running (cursor overlay, approvals for send/pay/delete,
notification reader, Quick Settings tile, Control API refusals, live voice, landscape, chat storage, memory
lessons, first-run wizard, recovery after a kill). Fix what it finds, batch into one build, publish a
prerelease each time. Then B2 re-check the previous topic when he asks "is this correct?", and B3 a results-table source
for last and next match. B1 and B4 are done. Then the owner phone test on his phone with his key: the Barcelona question, then "ومين سجل؟",
then a general question, a code question, and airplane mode. Then the visual accessibility sweep on a screen, at font scale 2.0, 320 dp wide, in
landscape, with the keyboard open, and with TalkBack in use, then fill the screenshot column of the
two tables in docs/UI_REFERENCE.md and docs/UI_AUDIT.md from what the screens actually show. That is
blocked on his answer about spending the cloud phone balance; until he answers, nothing visual
changes on a guess.

Branch and heads: feature/ui-chatgpt is where all UI work goes, and only there. feature/realtime-agent
carries the agent engine and stays at 1bef68c. main stays at c4e3064. Never push UI work to either.

Version: 1.44.74 (141) in app/src/main/java/com/freeslide/Version.java, which holds NAME and CODE, and build.sh reads them, so
the manifest, the file name and the app cannot disagree. A release is one bump plus one commit plus
one prerelease, and the release body carries the fresh-clone exit codes and the sha256 of the asset as
downloaded.

How to pick this up cold, in the workspace box:
    export JAVA_HOME=/tmp/jdk17 PATH=/tmp/jdk17/bin:$PATH ANDROID_HOME=/tmp/sdk2
    export FREESLIDE_KEYSTORE=/workspace/signing/freeslide.jks
    bash test.sh     # plain javac and java, no Gradle, no libraries
    bash build.sh    # writes build/freeslide-<version>-debug.apk
Signing: /workspace/signing/freeslide.jks, alias androiddebugkey, password android, certificate
SHA-256 7de1c1370c4618ae3a104c4be64d5f075fa39661cdd3d5a1e2c7d3b1a92cee19. Every release needs that
same certificate or Android refuses the update. A clone has no keystore, so a clone build needs
FREESLIDE_KEYSTORE set. The GitHub token lives in /tmp/ghtok and is revoked at the end of the session.

## Risks

- Nothing is rendered. Every "done in code" row in the tables means the code exists, compiles and is
  tested, not that a person has seen it. A reviewer reading the tables must not read them as seen.
- The onboarding illustrations are missing on purpose: the art has to be original, so there is no
  mascot or picture yet. Rows 2, 3, 4 and 12 of the clip table stay PARTIAL until there is art.
- A fresh install with no key used to leave the drawer's chat list blank under "Chats". It now says
  there are no chats yet, in one line (DrawerList.emptyLine, wired in MainActivity.renderChats), and
  test/DrawerTest.java fails if the branch or the wiring disappears.
- The screenshot round is the only way to close the visual rows, and it costs cloud phone balance that
  he has not approved spending.
- Grounding on gemini-2.5-flash-lite is free of charge up to 500 RPD on the Free tier, shared with
  Flash (Google's pricing page, read 31 Dec 2026). The app counts it in the credit ledger but reserves
  no dollars; if that limit is ever exceeded the call 429s and the answer falls back, saying so.
- The search suggestions are a requirement, not a courtesy: Gemini API Additional Terms, section
  "Grounding with Google Search" (https://ai.google.dev/gemini-api/docs/terms, read 31 December 2026),
  "will only display the Grounded Results with the associated Search Suggestion(s)", "up to a maximum of
  5 Search Suggestions", and "will not modify, or intersperse any other content with" them. They are
  drawn unmodified in a WebView with JavaScript off, live only.
- Storage, his decision at 6:38 on 31 December 2026, which he can overturn: only the answer text is
  written, with no links and no suggestions, so a reopened chat shows the text and its date and runs no
  new search. The terms' own limit is applied: the same section allows storing the text of a Grounded
  Result "for up to two (2) years" in the end user's chat history, so Stored.KEEP_MS is two years and a
  message older than that is dropped when the file is read. A build before this one stored suggestion
  blocks; Chats.load rewrites the file once when it finds one, so those are deleted, not only stopped.
- What a reader loses on an old grounded answer: the source line and Google's suggestions are display
  only, so coming back to the answer later shows the words and the date and no links at all.
- The grounded call streams (streamGenerateContent?alt=sse, one bubble that grows, the finished answer
  replaces it and only the finished answer is stored). The feed fallback does not stream: it has no
  stream to read.
- The must-not-break files (.100x/must-not-break/*.txt) are checked for shape, not for truth: they prove
  a pass named a failure, an expected result and evidence, not that the evidence is the right evidence.
  Read the evidence file, not only the summary line.

## Must not break this pass

Pass P1: the state file, the record, the drawer's empty chat list, and the grounded search call. Evidence for each guarded
failure is one file per kind under .100x/must-not-break/: stale-state.txt, drawer-empty.txt, unaccounted-call.txt.

Pass P2, from the first device round: tier-off-screen.txt (the one-tap tier was never on a fresh install's
screen, guarded by test/HomeCardTest.java), unknown-front-hard.txt (a working open logged FAILED, guarded by
test/GateTest.java) and tile-not-findable.txt (the tile could not be verified from the shade, guarded by
test/TileTest.java) and cursor-never-drawn.txt (the pointer was never on the screen, guarded by
test/CursorLayerTest.java) and ask-machine-words.txt (the approval read as an element dump, guarded by
test/AskTest.java), cursor-invisible-again.txt (the pointer was drawn for 220 ms from a thread that could
not add a window, guarded by test/CursorLayerTest.java) and ask-not-in-app.txt (the question was only in the
shade, guarded by test/AskSurfaceTest.java), deny-bare-failed.txt (a no ended as "failed", guarded by
test/AskTest.java), background-question.txt (Android's own dialog stalled the run, guarded by
test/PromptTest.java) and logs-unreadable.txt (the log could not be scrolled or copied whole, guarded by
test/LogsBoxTest.java), card-contradicts-ledger.txt and failed-call-charged.txt (both money said wrongly,
guarded by test/MoneyWordsTest.java) and call-wrong-language.txt (the live call answered in a language
nobody chose, guarded by test/LanguageTest.java), chip-over-call.txt and ledger-dump-visible.txt (both about what a
new person meets, guarded by test/PolishTest.java) and allow-once-stalls.txt (Allow once cleared the ask and nothing ran,
guarded by test/AskSurfaceTest.java) and call-cut-at-first-sound.txt (the reply died at the first sound in
the room, guarded by test/BargeInTest.java), logs-clipped.txt (the log could not be read on a device, guarded by
test/LogsBoxTest.java) and package-names-leak.txt (package ids reached the person, guarded by
test/InterruptedTest.java), bubble-jargon.txt (the machine's verdict words reached the person, guarded by
test/InterruptedTest.java) and lite-model-runs.txt (the run used the weakest model, guarded by
test/RunModelTest.java). Each one holds the failure, the expected result, the check that guards it, and the
failing run followed by the passing run.
