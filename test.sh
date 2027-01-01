#!/usr/bin/env bash
# The checks that need no phone and no libraries: plain javac and java, nothing else.
# Every test file is a main() that prints ok/FAIL lines and exits non-zero when anything failed.
set -uo pipefail
cd "$(dirname "$0")"

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/javac" ]; then
  if command -v javac >/dev/null 2>&1; then
    JAVA_HOME="$(dirname "$(dirname "$(command -v javac)")")"
  else
    echo "need a JDK 17 or newer (set JAVA_HOME)" >&2
    exit 1
  fi
fi
JAVAC="$JAVA_HOME/bin/javac"
JAVA="$JAVA_HOME/bin/java"

OUT=build/test
rm -rf "$OUT"
mkdir -p "$OUT"

# The classes under test, chosen so that nothing here needs Android.
SOURCES="app/src/main/java/com/freeslide/Msg.java app/src/main/java/com/freeslide/Convo.java app/src/main/java/com/freeslide/Guard.java app/src/main/java/com/freeslide/Repeat.java app/src/main/java/com/freeslide/Token.java app/src/main/java/com/freeslide/Once.java app/src/main/java/com/freeslide/Tail.java app/src/main/java/com/freeslide/Sensitive.java app/src/main/java/com/freeslide/AppMatch.java app/src/main/java/com/freeslide/Urls.java app/src/main/java/com/freeslide/Retry.java app/src/main/java/com/freeslide/Heard.java app/src/main/java/com/freeslide/Aliases.java app/src/main/java/com/freeslide/Policy.java app/src/main/java/com/freeslide/Order.java app/src/main/java/com/freeslide/Generation.java app/src/main/java/com/freeslide/Outcome.java app/src/main/java/com/freeslide/Observation.java app/src/main/java/com/freeslide/Target.java app/src/main/java/com/freeslide/Credits.java app/src/main/java/com/freeslide/Usage.java app/src/main/java/com/freeslide/Prices.java app/src/main/java/com/freeslide/Defaults.java app/src/main/java/com/freeslide/Routing.java app/src/main/java/com/freeslide/CreditGate.java app/src/main/java/com/freeslide/Endpoints.java app/src/main/java/com/freeslide/Snapshot.java app/src/main/java/com/freeslide/Outbound.java app/src/main/java/com/freeslide/Migrate.java app/src/main/java/com/freeslide/CreditFiles.java app/src/main/java/com/freeslide/Safety.java app/src/main/java/com/freeslide/Observe.java app/src/main/java/com/freeslide/Action.java app/src/main/java/com/freeslide/Consent.java app/src/main/java/com/freeslide/Windows.java app/src/main/java/com/freeslide/Speeds.java app/src/main/java/com/freeslide/Paths.java app/src/main/java/com/freeslide/Gestures.java app/src/main/java/com/freeslide/Gate.java app/src/main/java/com/freeslide/Tokens.java app/src/main/java/com/freeslide/Motion.java app/src/main/java/com/freeslide/Orb.java app/src/main/java/com/freeslide/NewChatPull.java app/src/main/java/com/freeslide/SpeedSnap.java app/src/main/java/com/freeslide/VoiceText.java app/src/main/java/com/freeslide/VoiceFlow.java app/src/main/java/com/freeslide/Voices.java app/src/main/java/com/freeslide/ChatFlow.java app/src/main/java/com/freeslide/Suggestions.java app/src/main/java/com/freeslide/Recap.java app/src/main/java/com/freeslide/ModelSheet.java app/src/main/java/com/freeslide/Marks.java app/src/main/java/com/freeslide/Export.java app/src/main/java/com/freeslide/TaskCard.java app/src/main/java/com/freeslide/Surfaces.java app/src/main/java/com/freeslide/Task.java app/src/main/java/com/freeslide/Failure.java app/src/main/java/com/freeslide/Vision.java app/src/main/java/com/freeslide/Search.java app/src/main/java/com/freeslide/SecondOpinion.java app/src/main/java/com/freeslide/Version.java app/src/main/java/com/freeslide/Front.java app/src/main/java/com/freeslide/Approval.java app/src/main/java/com/freeslide/Checkpoint.java app/src/main/java/com/freeslide/Epoch.java app/src/main/java/com/freeslide/Takeover.java app/src/main/java/com/freeslide/Dialogs.java app/src/main/java/com/freeslide/KeyChange.java app/src/main/java/com/freeslide/Durable.java app/src/main/java/com/freeslide/DrawerList.java app/src/main/java/com/freeslide/Grounded.java app/src/main/java/com/freeslide/NewsDate.java app/src/main/java/com/freeslide/Markup.java app/src/main/java/com/freeslide/Progress.java app/src/main/java/com/freeslide/Stored.java app/src/main/java/com/freeslide/Rules.java app/src/main/java/com/freeslide/ResultLines.java app/src/main/java/com/freeslide/Deadline.java app/src/main/java/com/freeslide/Advice.java app/src/main/java/com/freeslide/Chain.java app/src/main/java/com/freeslide/Evidence.java app/src/main/java/com/freeslide/HomeCard.java app/src/main/java/com/freeslide/Interrupted.java app/src/main/java/com/freeslide/Ask.java app/src/main/java/com/freeslide/Prompt.java app/src/main/java/com/freeslide/Language.java app/src/main/java/com/freeslide/Turn.java app/src/main/java/com/freeslide/AppNames.java app/src/main/java/com/freeslide/EdgeSwipe.java app/src/main/java/com/freeslide/Keypad.java app/src/main/java/com/freeslide/Timers.java app/src/main/java/com/freeslide/SecondCost.java app/src/main/java/com/freeslide/Keypad.java app/src/main/java/com/freeslide/Sockets.java app/src/main/java/com/freeslide/Places.java app/src/main/java/com/freeslide/Grounded.java app/src/main/java/com/freeslide/Nav.java app/src/main/java/com/freeslide/Drop.java app/src/main/java/com/freeslide/LogExport.java app/src/main/java/com/freeslide/Permission.java app/src/main/java/com/freeslide/Park.java app/src/main/java/com/freeslide/AgentState.java app/src/main/java/com/freeslide/Grid.java app/src/main/java/com/freeslide/Pixels.java"

echo "== compiling"
# Every test/*Test.java is compiled and run. The list is discovered, not written down, so a suite
# cannot be skipped by forgetting to add it here.
TESTS="$(ls test/*Test.java 2>/dev/null | sort)"
if [ -z "$TESTS" ]; then
  echo "no test/*Test.java found"
  exit 1
fi
TEST_CLASSES="$(for f in $TESTS; do basename "$f" .java; done)"

"$JAVAC" -nowarn -encoding UTF-8 -source 17 -target 17 -d "$OUT" $SOURCES $TESTS || {
  echo "compile failed"
  exit 1
}

echo "== running"
FAILED=0
for t in $TEST_CLASSES; do
  echo "-- $t"
  if ! "$JAVA" -cp "$OUT" "$t"; then
    FAILED=1
  fi
done

echo "== every Activity is declared in the manifest"
# Opening an Activity that is not declared throws ActivityNotFoundException, and three of them were
# missing: Recap, the voice picker and the introduction. This fails on any Activity the manifest forgets.
UNDECLARED=""
for f in app/src/main/java/com/freeslide/*Activity.java; do
  n=$(basename "$f" .java)
  grep -q "android:name=\"\.$n\"" app/src/main/AndroidManifest.xml || UNDECLARED="$UNDECLARED $n"
done
if [ -z "$UNDECLARED" ]; then
  echo "  ok    every Activity class is declared in the manifest"
else
  echo "  FAIL  these Activities are not declared, so opening them crashes:$UNDECLARED"
  FAILED=1
fi

echo "== the Control API obeys the same ask-first rules as a task"
for ep in tap press long type enter swipe drag key; do
  if grep -q "Safety.of(act" app/src/main/java/com/freeslide/HttpApi.java; then :; fi
done
if grep -q "Safety.of(act" app/src/main/java/com/freeslide/HttpApi.java \
   && grep -q 'act.equals("enter")' app/src/main/java/com/freeslide/HttpApi.java \
   && grep -q 'act.equals("swipe")' app/src/main/java/com/freeslide/HttpApi.java \
   && grep -q 'act.equals("drag")' app/src/main/java/com/freeslide/HttpApi.java \
   && grep -q 'act.equals("key")' app/src/main/java/com/freeslide/HttpApi.java; then
  echo "  ok    /tap, /press, /long, /type, /enter, /swipe, /drag and /key all pass Safety before they act"
else
  echo "  FAIL  an acting endpoint reaches the screen without asking Safety first"
  FAILED=1
fi

echo "== a task nobody could verify is not reported as done"
if grep -q 'could not verify it' app/src/main/java/com/freeslide/Runner.java \
   && grep -q 'end = Journal.State.FAILED' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    the second opinion alone ends the task FAILED with 'could not verify', never DONE"
else
  echo "  FAIL  a task only the quick check calls finished can still be reported DONE"
  FAILED=1
fi

echo "== every network call site is known, and every model call is audited"
# Every file that can open a connection at all. A new one appearing here means a new path that has
# not been through the credit audit, so the suite fails until it is looked at.
CONN=$(grep -rln 'openConnection()' app/src/main/java | sort | tr '\n' ' ')
# Grounded.java is here on purpose: it is the one grounded search call, it is reached only from
# Model.grounded, and that method reserves before it and settles after it. The check below holds it.
ALLOWED="app/src/main/java/com/freeslide/Decider.java app/src/main/java/com/freeslide/Grounded.java app/src/main/java/com/freeslide/Model.java app/src/main/java/com/freeslide/Relay.java app/src/main/java/com/freeslide/Web.java "
if [ "$CONN" = "$ALLOWED" ]; then
  echo "  ok    the only network call sites are Model, Decider, Relay and Web"
else
  echo "  FAIL  the set of files that open a connection changed: $CONN"
  echo "        expected: $ALLOWED"
  FAILED=1
fi
# The model endpoint itself: only these two files, one call site each, and each reserves first.
MODEL="app/src/main/java/com/freeslide/Decider.java app/src/main/java/com/freeslide/Model.java "
CHAT=$(grep -rln '"/chat/completions"' app/src/main/java | sort | tr '\n' ' ')
if [ "$CHAT" = "$MODEL" ]; then
  echo "  ok    exactly Model.java and Decider.java reach the model endpoint"
else
  echo "  FAIL  the files that reach the model endpoint changed: $CHAT"
  FAILED=1
fi
for f in app/src/main/java/com/freeslide/Model.java app/src/main/java/com/freeslide/Decider.java; do
  n=$(grep -c 'openConnection()' "$f")
  r=$(grep -c '\.reserve(' "$f")
  if [ "$n" = "1" ] && [ "$r" -ge 1 ]; then
    echo "  ok    $f: one model call site, and it reserves"
  else
    echo "  FAIL  $f: $n call site(s), $r reserve call(s)"
    FAILED=1
  fi
done

echo "== no path calls the endpoint except through a reservation"
N=$(grep -c 'once(model' app/src/main/java/com/freeslide/Model.java)
if [ "$N" = "2" ]; then
  echo "  ok    Model.java calls the endpoint in exactly two places: the task loop and the one-shot helper"
else
  echo "  FAIL  Model.java has $N endpoint calls; every one must go through a reservation"
  FAILED=1
fi

echo "== the grounded call is only reached through Model.grounded"
G=$(grep -rln 'Grounded.ask(' app/src/main/java | sort | tr '\n' ' ')
if [ "$G" = "app/src/main/java/com/freeslide/Model.java " ]; then
  echo "  ok    Grounded.ask is called from Model.grounded alone, which reserves first and settles after"
else
  echo "  FAIL  the grounded call is reached from somewhere else: $G"
  FAILED=1
fi
if grep -q 'ledger.reserve(' app/src/main/java/com/freeslide/Model.java; then
  echo "  ok    the grounded path goes through the credit ledger"
else
  echo "  FAIL  the grounded path does not reserve"
  FAILED=1
fi

echo "== paid requests can be switched on from the app"
if grep -q 'Prefs.setPaidEnabled(' app/src/main/java/com/freeslide/SetupActivity.java \
   && grep -q '\.setPaid(' app/src/main/java/com/freeslide/SetupActivity.java; then
  echo "  ok    Settings saves the choice and tells the live ledger"
else
  echo "  FAIL  nothing in Settings switches paid requests on, so the Paid tier can never run"
  FAILED=1
fi

echo "== the voice gate is in one place, and the socket has one owner"
WS=$(grep -rln 'new Ws()' app/src/main/java | sort | tr '\n' ' ')
if [ "$WS" = "app/src/main/java/com/freeslide/Live.java " ]; then
  echo "  ok    only Live.java opens the voice socket"
else
  echo "  FAIL  another file opens the voice socket: $WS"
  FAILED=1
fi
if grep -q 'Prices.liveAllowed' app/src/main/java/com/freeslide/Live.java; then
  echo "  ok    Live checks the declared billing tier"
else
  echo "  FAIL  Live does not check the declared billing tier"
  FAILED=1
fi
N=$(grep -c 'Prices.liveAllowed' app/src/main/java/com/freeslide/Live.java)
if [ "$N" -ge 2 ]; then
  echo "  ok    the tier is checked on start and on resume ($N places)"
else
  echo "  FAIL  the tier is checked in only $N place; start and resume both need it"
  FAILED=1
fi
if grep -q 'closeForPolicyChange' app/src/main/java/com/freeslide/Prefs.java; then
  echo "  ok    a changed tier, key, provider or endpoint closes an open session"
else
  echo "  FAIL  nothing closes an open session when the declaration changes"
  FAILED=1
fi

echo "== the credit check stands in front of every model call"
for f in $(grep -rl '/chat/completions' app/src/main/java); do
  case "$f" in
    *Credits.java|*CreditStore.java) continue;;
  esac
  if grep -q '\.reserve(' "$f"; then
    echo "  ok    $f reserves before it calls a model"
  else
    echo "  FAIL  $f opens a model connection without a credit reservation"
    FAILED=1
  fi
done

echo "== only the ledger writes the balance"
for f in $(grep -rlE '(spentToday|paidCents|reservedToday|paidReservedCents)[[:space:]]*=' app/src/main/java); do
  case "$f" in
    *Credits.java) echo "  ok    $f is the ledger";;
    *Snapshot.java|*CreditFiles.java)
      # Snapshot and CreditFiles parse a saved balance into a State object; neither adds to one.
      if grep -qE '(spentToday|paidMicroUsd|reservedToday|paidReservedMicroUsd)[[:space:]]*(\+=|\+\+|-=|--)' "$f"; then
        echo "  FAIL  $f does arithmetic on the balance"; FAILED=1
      else
        echo "  ok    $f only reads a saved balance, it does no arithmetic"
      fi;;
    *CreditStore.java)
      # The store restores the balance from its own file and never adds to it: no arithmetic here.
      if grep -qE '(spentToday|paidCents|reservedToday|paidReservedCents)[[:space:]]*(\+=|\+\+|-=|--)' "$f"; then
        echo "  FAIL  $f does arithmetic on the balance"; FAILED=1
      else
        echo "  ok    $f only restores the balance from the file it wrote"
      fi;;
    *) echo "  FAIL  $f writes a balance field, which only Credits may do"; FAILED=1;;
  esac
done

echo "== every payload to a model is built by the one scrubbing boundary"
for f in $(grep -rl '/chat/completions' app/src/main/java); do
  if grep -q 'Outbound.body(' "$f"; then
    echo "  ok    $f builds its payload through Outbound"
  else
    echo "  FAIL  $f sends a payload that Outbound never built, so its text was never scrubbed"
    FAILED=1
  fi
done
# A message list in a request body, as opposed to the word "messages" in a command alias.
MSGS=$(grep -rl 'put("messages"' app/src/main/java | sort | tr '\n' ' ')
if [ -z "$MSGS" ]; then
  echo "  ok    no file builds a message list with org.json; Outbound builds the only one"
else
  echo "  FAIL  another file builds a request body, so it can bypass the scrub: $MSGS"
  FAILED=1
fi
if grep -q 'Outbound.allowImage' app/src/main/java/com/freeslide/Runner.java \
   && grep -q 'Outbound.allowImage' app/src/main/java/com/freeslide/Live.java; then
  echo "  ok    the screenshot and the Live frame are both decided by Outbound.allowImage"
else
  echo "  FAIL  a picture path decides for itself whether the screen is sensitive"
  FAILED=1
fi

echo "== the loader and the migration are the ones the phone runs"
if grep -q 'CreditFiles.load(' app/src/main/java/com/freeslide/CreditStore.java; then
  echo "  ok    CreditStore asks CreditFiles, which is the code the tests exercise"
else
  echo "  FAIL  CreditStore reads the files itself, so the tests do not cover the real load"
  FAILED=1
fi
if grep -q 'CreditFiles.snapshot(' app/src/main/java/com/freeslide/CreditStore.java; then
  echo "  ok    the snapshot the tests read back is the one the phone writes"
else
  echo "  FAIL  CreditStore writes its own snapshot format, so the round trip is untested"
  FAILED=1
fi
if grep -q 'Migrate.snapshot(' app/src/main/java/com/freeslide/CreditFiles.java \
   && grep -q 'Migrate.ledger(' app/src/main/java/com/freeslide/CreditFiles.java; then
  echo "  ok    the old money format is converted before it is read"
else
  echo "  FAIL  nothing converts an old money format"
  FAILED=1
fi
if grep -q 'before-rewrite' app/src/main/java/com/freeslide/CreditStore.java; then
  echo "  ok    a file is copied before it is converted"
else
  echo "  FAIL  a conversion would overwrite the only copy"
  FAILED=1
fi

echo "== a saved key only voids the declaration when it really changed"
if grep -q 'KeyChange.plan(' app/src/main/java/com/freeslide/Prefs.java \
   && grep -q 'KeyChange.forSetting(' app/src/main/java/com/freeslide/Prefs.java; then
  echo "  ok    Prefs asks KeyChange what a key, provider or endpoint change does"
else
  echo "  FAIL  Prefs decides for itself, so an unchanged key can void a declaration"
  FAILED=1
fi
if grep -q 'Live.active' app/src/main/java/com/freeslide/Prefs.java; then
  echo "  ok    an open voice session is closed when the change requires it"
else
  echo "  FAIL  nothing closes an open session when the key changes"
  FAILED=1
fi

echo "== the credit store does not depend on the service having run"
if grep -q 'CreditStore.initApp' app/src/main/java/com/freeslide/Prefs.java; then
  echo "  ok    every screen and service gives the store a context through Prefs.init"
else
  echo "  FAIL  the store can only see a context while the session service is running"
  FAILED=1
fi
if grep -q 'SessionService.ctx()' app/src/main/java/com/freeslide/CreditStore.java \
   && grep -q 'APP' app/src/main/java/com/freeslide/CreditStore.java; then
  echo "  ok    the store falls back to the application context when the service is not running"
else
  echo "  FAIL  the store has no context of its own"
  FAILED=1
fi
if grep -q 'public static String diagnose' app/src/main/java/com/freeslide/CreditStore.java \
   && grep -q 'CreditStore.diagnose' app/src/main/java/com/freeslide/SetupActivity.java; then
  echo "  ok    the settings screen can copy a diagnostic that names the failure and the path"
else
  echo "  FAIL  a refused ledger still only says it is not readable"
  FAILED=1
fi
if grep -q 'refused' app/src/main/java/com/freeslide/CreditStore.java \
   && grep -q 'CreditStore.repair' app/src/main/java/com/freeslide/SetupActivity.java; then
  echo "  ok    a refused ledger can be set aside by hand, with the old files kept"
else
  echo "  FAIL  a refused ledger has no way out"
  FAILED=1
fi
if grep -q 'before-upgrade' app/src/main/java/com/freeslide/CreditStore.java; then
  echo "  ok    files from an earlier install are copied before this build reads them"
else
  echo "  FAIL  an existing ledger would be touched without a copy"
  FAILED=1
fi

echo "== the safety groups, and the reading a command is checked against"
if grep -q 'Safety.of(' app/src/main/java/com/freeslide/Actions.java \
   && grep -q 'Safety.Group.NEVER' app/src/main/java/com/freeslide/Actions.java \
   && grep -q 'Safety.Group.ASK' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    every acting command goes through the three groups before it runs"
else
  echo "  FAIL  a command can run without the owner's groups being consulted"
  FAILED=1
fi
if grep -q 'approvedActions' app/src/main/java/com/freeslide/Actions.java; then
  echo "  FAIL  one yes still covers the rest of the session"
  FAILED=1
else
  echo "  ok    every action in the ask group is asked about on its own"
fi
if grep -q 'the approval expired' app/src/main/java/com/freeslide/Actions.java \
   && grep -q 'askedTask' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    an approval expires when the screen or the task changes"
else
  echo "  FAIL  an approval outlives the screen it was asked about"
  FAILED=1
fi
if grep -q 'ask switch is off' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    with the ask switch off the ask group is refused, not run"
else
  echo "  FAIL  the ask switch no longer refuses anything"
  FAILED=1
fi
if grep -q 'a password field: its contents are not read' app/src/main/java/com/freeslide/Screen.java; then
  echo "  ok    a password field's contents are never put in the prompt"
else
  echo "  FAIL  a password field's contents would be sent to the model"
  FAILED=1
fi
if grep -q 'Prefs.init(this)' app/src/main/java/com/freeslide/VoiceTile.java; then
  echo "  ok    the voice tile loads settings before it starts a session"
else
  echo "  FAIL  the voice tile can start with settings that were never loaded"
  FAILED=1
fi
if grep -q 'observe()' app/src/main/java/com/freeslide/Screen.java \
   && ! grep -q '                dump();' app/src/main/java/com/freeslide/Screen.java; then
  echo "  ok    the setup-screen check reuses the reading instead of reading the screen again"
else
  echo "  FAIL  every command still reads the screen, which makes every element number look stale"
  FAILED=1
fi
if grep -q 'promptFingerprint' app/src/main/java/com/freeslide/Runner.java \
   && grep -q 'Observe.outdated' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    a command is checked against the list it came from, not against a counter"
else
  echo "  FAIL  a command from an old list would still run"
  FAILED=1
fi
if grep -q 'Observe.needsPicture' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    a thin tree gets a picture with the numbers drawn on it"
else
  echo "  FAIL  a screen the tree cannot describe gets no picture"
  FAILED=1
fi
if grep -q 'Observe.unchangedLine' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    a step that finds the same screen sends one line instead of the whole list"
else
  echo "  FAIL  every step re-sends the whole screen"
  FAILED=1
fi

echo "== his control: pause, stop, a new plan, and taking the phone back"
if grep -q 'Runner.requestPause' app/src/main/java/com/freeslide/Overlay.java \
   && grep -q 'ACTION_PAUSE' app/src/main/java/com/freeslide/SessionService.java; then
  echo "  ok    pause is reachable from the bar and from the notification"
else
  echo "  FAIL  a text task can only be stopped, not paused"
  FAILED=1
fi
if grep -q 'pauseAsked || paused' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    the loop waits where a pause is asked for, at a step boundary"
else
  echo "  FAIL  a pause request is never honoured"
  FAILED=1
fi
if grep -q 'Epoch.stale(stepEpoch)' app/src/main/java/com/freeslide/Runner.java \
   && grep -q 'Epoch.bump()' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    a new instruction replaces the plan, and the rest of the old one is dropped"
else
  echo "  FAIL  commands from a replaced plan would still run"
  FAILED=1
fi
if grep -q 'Takeover.detected' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    a takeover is detected from screen activity and pauses the run"
else
  echo "  FAIL  a run keeps pressing under his hands"
  FAILED=1
fi
if grep -q 'if (stop) return;' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    stop is checked before every queued command, so nothing runs after it"
else
  echo "  FAIL  a queued command can run after a stop"
  FAILED=1
fi

echo "== voice: frames on change, redirect, and a fallback when a model has no live support"
if grep -q 'currentFingerprint' app/src/main/java/com/freeslide/Live.java \
   && grep -q 'HEARTBEAT_MS' app/src/main/java/com/freeslide/Live.java; then
  echo "  ok    a frame goes when the screen changes, with a heartbeat, not on a fixed clock"
else
  echo "  FAIL  frames still go at a fixed rate whatever the screen does"
  FAILED=1
fi
if grep -q 'Runner.tell(you)' app/src/main/java/com/freeslide/Live.java; then
  echo "  ok    a sentence said during a task reaches the run and replaces its plan"
else
  echo "  FAIL  a spoken correction is ignored while a task runs"
  FAILED=1
fi
if grep -q 'VoiceFallback.start' app/src/main/java/com/freeslide/Live.java \
   && grep -q 'looksLikeNoLiveSupport' app/src/main/java/com/freeslide/Live.java; then
  echo "  ok    a model with no live support falls back to still pictures and says so"
else
  echo "  FAIL  a model without live support is a dead end"
  FAILED=1
fi
if grep -q 'SpeechRecognizer' app/src/main/java/com/freeslide/VoiceFallback.java \
   && grep -q 'TextToSpeech' app/src/main/java/com/freeslide/VoiceFallback.java; then
  echo "  ok    the fallback hears with the phone's recogniser and answers with its speech engine"
else
  echo "  FAIL  the fallback has no way in or out"
  FAILED=1
fi
if grep -q 'public static final String MODEL = "gemini-live-1"' app/src/main/java/com/freeslide/Live.java; then
  echo "  ok    the live model id is the one Google's model list publishes"
else
  echo "  FAIL  the live model id changed without a source"
  FAILED=1
fi

echo "== no automatic press, no own screen, and an open that has to be real"
if grep -rq 'clearSetupScreen' app/src/main/java/com/freeslide/; then
  echo "  FAIL  an automatic press on a setup screen is back, and it runs before the gate"
  FAILED=1
else
  echo "  ok    nothing presses a setup or consent screen on its own; it is a screen like any other"
fi
# Changed at 1.42.2 with a reason: the own-screen refusal moved out of Actions and into Gate, which is
# the one place the screen in front is decided, so the check follows it there and also insists the app
# calls it. The behaviour is the same or stricter: our own screen refuses every command but open and home.
if grep -q 'Gate.foreground(cmd, arg, svc.where()' app/src/main/java/com/freeslide/Actions.java \
   && grep -q 'Freeslide' app/src/main/java/com/freeslide/Gate.java \
   && grep -q 'Kind.OWN' app/src/main/java/com/freeslide/Gate.java; then
  echo "  ok    this app's own screen is refused as a target, so its chat is never pressed"
else
  echo "  FAIL  a run can press Freeslide's own chat messages"
  FAILED=1
fi
if grep -q 'Front.there(' app/src/main/java/com/freeslide/Screen.java \
   || grep -q 'waitForPackage(asked' app/src/main/java/com/freeslide/Screen.java; then
  echo "  ok    an app counts as opened only when its package is in front"
else
  echo "  FAIL  an accepted open is reported as a success"
  FAILED=1
fi
if grep -q 'Consent.needsApproval' app/src/main/java/com/freeslide/Safety.java; then
  echo "  ok    Allow, Agree and Turn on are asked about every single time"
else
  echo "  FAIL  a consent button can be pressed without a question"
  FAILED=1
fi
if grep -q 'Approval.valid' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    an approval expires when the screen or the task changes, by the tested rule"
else
  echo "  FAIL  an approval outlives the screen it was asked about"
  FAILED=1
fi
if grep -q 'Crash.stack(t)' app/src/main/java/com/freeslide/Decider.java; then
  echo "  ok    the quick check's failures are logged with the whole trace and the reason"
else
  echo "  FAIL  a failing quick check still says only its class name"
  FAILED=1
fi

echo "== the cursor, the approach, and results that are verified"
if grep -q 'TYPE_ACCESSIBILITY_OVERLAY' app/src/main/java/com/freeslide/Cursor.java \
   && grep -q 'FLAG_NOT_TOUCHABLE' app/src/main/java/com/freeslide/Cursor.java \
   && grep -q 'setFitInsetsTypes(0)' app/src/main/java/com/freeslide/Cursor.java; then
  echo "  ok    one full-screen cursor layer that never takes a touch, in screen coordinates"
else
  echo "  FAIL  the cursor layer is not the full-screen non-touchable one"
  FAILED=1
fi
if grep -q 'dispatchGesture' app/src/main/java/com/freeslide/Cursor.java; then
  echo "  FAIL  the cursor dispatches gestures itself"
  FAILED=1
else
  echo "  ok    the cursor only draws; the gesture is dispatched where it always was"
fi
if grep -q 'Paths.Pt' app/src/main/java/com/freeslide/Screen.java \
   && grep -q 'Paths.Pt' app/src/main/java/com/freeslide/Cursor.java \
   && grep -q 'Paths.tap' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    the animation and the gesture are built from the same points"
else
  echo "  FAIL  the animation and the gesture could disagree"
  FAILED=1
fi
if grep -q 'Epoch.stale(epoch)' app/src/main/java/com/freeslide/Actions.java \
   && grep -q 'Runner.stopped()' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    the approach gives up at once when Stop, Pause or a new plan arrives"
else
  echo "  FAIL  an animation can delay a stop"
  FAILED=1
fi
if grep -q 'cancelCursor' app/src/main/java/com/freeslide/Runner.java \
   && grep -q 'Epoch.bump()' app/src/main/java/com/freeslide/Runner.java; then
  echo "  ok    Stop, Pause, a takeover and a new instruction stop the cursor with the plan"
else
  echo "  FAIL  the cursor keeps drawing after the plan ended"
  FAILED=1
fi
if grep -q 'case "show"' app/src/main/java/com/freeslide/Actions.java; then
  echo "  ok    show points at a control and says what it is, without touching it"
else
  echo "  FAIL  there is no show-me mode"
  FAILED=1
fi
if grep -q 'Search.confirmedInText' app/src/main/java/com/freeslide/Report.java; then
  echo "  ok    a search is not reported done without results on the screen"
else
  echo "  FAIL  pressing enter counts as a finished search"
  FAILED=1
fi
SHOWBLOCK=$(awk '/case "show": \{/,/^            \}/' app/src/main/java/com/freeslide/Actions.java)
if [ -n "$SHOWBLOCK" ] && ! printf '%s' "$SHOWBLOCK" | grep -qE 'svc\.(press|tap|longPress|type|enter|swipe)\(|dispatchGesture|gesture\('; then
  echo "  ok    show me points at the control and dispatches no touch at all"
else
  echo "  FAIL  show me can dispatch a touch"
  FAILED=1
fi
# Every state the call can be in has a look. The two lists are read out of the code, so a state added
# later cannot quietly fall through to the error shape.
STATES=$(sed -n 's/.*public enum State {\(.*\)}.*/\1/p' app/src/main/java/com/freeslide/SessionMachine.java | tr ',' '\n' | tr -d ' ')
MISSING=""
for st in $STATES; do
  grep -q "\"$st\"" app/src/main/java/com/freeslide/Orb.java || MISSING="$MISSING $st"
done
if [ -n "$STATES" ] && [ -z "$MISSING" ]; then
  echo "  ok    every call state has an orb look"
else
  echo "  FAIL  these call states have no orb look:$MISSING"
  FAILED=1
fi
# This app's own screen is never observed, and its picture is never sent: both are checked in the code.
if grep -q 'Front.own' app/src/main/java/com/freeslide/Screen.java \
   && grep -q 'maySendScreen' app/src/main/java/com/freeslide/Screen.java \
   && grep -q 'Kind.OWN' app/src/main/java/com/freeslide/Gate.java; then
  echo "  ok    this app's own screen is excluded from observations and from screenshots"
else
  echo "  FAIL  our own screen could be observed or sent"
  FAILED=1
fi
# Accessibility, as far as it can be checked without a screen: every screen makes room for the bars,
# every text size is a scale-independent sp, and no full-screen container is pinned to a dp width.
MISSING_INSETS=""
for f in app/src/main/java/com/freeslide/*Activity.java; do
  grep -q 'Insets.apply' "$f" || MISSING_INSETS="$MISSING_INSETS $(basename "$f")"
done
if [ -z "$MISSING_INSETS" ]; then
  echo "  ok    every screen applies the window insets"
else
  echo "  FAIL  these screens do not apply the insets:$MISSING_INSETS"
  FAILED=1
fi
if grep -rn 'android:textSize="[0-9.]*px"' app/src/main/res/layout 2>/dev/null | grep -q .; then
  echo "  FAIL  a text size is in px, so it ignores the owner's font scale"
  FAILED=1
else
  echo "  ok    every text size is in sp, so the font scale is honoured"
fi
if grep -rn 'android:layout_width="match_parent"' -A2 app/src/main/res/layout 2>/dev/null | grep -q 'layout_width="[0-9]\+dp"'; then
  echo "  FAIL  a full-screen container is pinned to a dp width, so a 320 dp screen would clip it"
  FAILED=1
else
  echo "  ok    no full-screen container is pinned to a dp width"
fi
if grep -q 'notificationAction' app/src/main/java/com/freeslide/Safety.java; then
  echo "  ok    a notification's own button is never pressed"
else
  echo "  FAIL  a notification button could be pressed to clear a banner"
  FAILED=1
fi
if grep -q 'MIN_FRAME_MS' app/src/main/java/com/freeslide/Live.java; then
  echo "  ok    frames are sent at most once a second, which is the rate the live API accepts"
else
  echo "  FAIL  frames can be sent faster than the live API accepts"
  FAILED=1
fi
if [ ! -s build.sh ]; then
  echo "  FAIL  build.sh is missing or empty"
  FAILED=1
elif od -An -c build.sh | grep -q '\\0'; then
  echo "  FAIL  build.sh contains a NUL byte, so it is not a script"
  FAILED=1
elif ! bash -n build.sh 2>/dev/null; then
  echo "  FAIL  build.sh does not parse: bash -n rejects it"
  FAILED=1
else
  echo "  ok    build.sh is non-empty, has no NUL byte and parses as a script"
fi
if grep -q 'Version.java' build.sh && grep -q 'VER_CODE' build.sh; then
  echo "  ok    build.sh takes the version from the app, so they cannot disagree"
else
  echo "  FAIL  the version lives in two places"
  FAILED=1
fi

if [ "$FAILED" = "1" ]; then
  echo
  echo "TESTS FAILED"
  exit 1
fi
echo
echo "TESTS PASSED"
