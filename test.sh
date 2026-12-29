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
SOURCES="app/src/main/java/com/freeslide/Msg.java app/src/main/java/com/freeslide/Convo.java app/src/main/java/com/freeslide/Guard.java app/src/main/java/com/freeslide/Repeat.java app/src/main/java/com/freeslide/Token.java app/src/main/java/com/freeslide/Once.java app/src/main/java/com/freeslide/Tail.java app/src/main/java/com/freeslide/Sensitive.java app/src/main/java/com/freeslide/AppMatch.java app/src/main/java/com/freeslide/Urls.java app/src/main/java/com/freeslide/Retry.java app/src/main/java/com/freeslide/Heard.java app/src/main/java/com/freeslide/Aliases.java app/src/main/java/com/freeslide/Policy.java app/src/main/java/com/freeslide/Order.java app/src/main/java/com/freeslide/Generation.java app/src/main/java/com/freeslide/Outcome.java app/src/main/java/com/freeslide/Observation.java app/src/main/java/com/freeslide/Target.java"

echo "== compiling"
"$JAVAC" -nowarn -encoding UTF-8 -source 17 -target 17 -d "$OUT" $SOURCES test/ConvoTest.java test/GuardTest.java test/RepeatTest.java test/OnceTest.java test/TailTest.java test/SensitiveTest.java test/AppMatchTest.java test/UrlsTest.java test/RetryTest.java test/HeardTest.java test/AliasesTest.java test/PolicyTest.java test/OrderTest.java test/GenerationTest.java test/OutcomeTest.java test/ObservationTest.java test/TargetTest.java || {
  echo "compile failed"
  exit 1
}

echo "== running"
FAILED=0
for t in ConvoTest GuardTest RepeatTest OnceTest TailTest SensitiveTest AppMatchTest UrlsTest RetryTest HeardTest AliasesTest PolicyTest OrderTest GenerationTest OutcomeTest ObservationTest TargetTest; do
  echo "-- $t"
  if ! "$JAVA" -cp "$OUT" "$t"; then
    FAILED=1
  fi
done

if [ "$FAILED" = "1" ]; then
  echo
  echo "TESTS FAILED"
  exit 1
fi
echo
echo "TESTS PASSED"
