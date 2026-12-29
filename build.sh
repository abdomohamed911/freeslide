#!/usr/bin/env bash
# Builds the debug APK with the Android SDK tools directly: no Gradle, no dependencies.
set -euo pipefail
cd "$(dirname "$0")"

# ---- a JDK 17 or newer
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/javac" ]; then
  if command -v javac >/dev/null 2>&1; then
    JAVA_HOME="$(dirname "$(dirname "$(command -v javac)")")"
  else
    echo "need a JDK 17 or newer (set JAVA_HOME)" >&2
    exit 1
  fi
fi
export PATH="$JAVA_HOME/bin:$PATH"
JAVAC="$JAVA_HOME/bin/javac"

# ---- the Android SDK: platform 35 and build-tools 35
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
if [ ! -f "$SDK/platforms/android-35/android.jar" ] || [ ! -x "$SDK/build-tools/35.0.0/aapt2" ]; then
  SDK="$PWD/.sdk"
  mkdir -p "$SDK"
  echo "downloading the Android SDK pieces into .sdk"
  [ -f "$SDK/platform-35.zip" ] || curl -fsSL -o "$SDK/platform-35.zip" https://dl.google.com/android/repository/platform-35_r02.zip
  [ -f "$SDK/build-tools-35.zip" ] || curl -fsSL -o "$SDK/build-tools-35.zip" https://dl.google.com/android/repository/build-tools_r35_linux.zip
  mkdir -p "$SDK/platforms" "$SDK/build-tools"
  [ -d "$SDK/platforms/android-35" ] || unzip -q -o "$SDK/platform-35.zip" -d "$SDK/platforms"
  if [ ! -d "$SDK/build-tools/35.0.0" ]; then
    unzip -q -o "$SDK/build-tools-35.zip" -d "$SDK/build-tools-tmp"
    mv "$SDK/build-tools-tmp/android-15" "$SDK/build-tools/35.0.0"
    rm -rf "$SDK/build-tools-tmp"
  fi
fi

ANDROID_JAR="$SDK/platforms/android-35/android.jar"
BT="$SDK/build-tools/35.0.0"
OUT=build
# The version comes from the app itself, so the file name, the manifest and the app agree.
VER_NAME=$(sed -n 's/.*String NAME = "\(.*\)";.*/\1/p' app/src/main/java/com/freeslide/Version.java)
VER_CODE=$(sed -n 's/.*int CODE = \([0-9]*\);.*/\1/p' app/src/main/java/com/freeslide/Version.java)
if [ -z "$VER_NAME" ] || [ -z "$VER_CODE" ]; then
  echo "cannot read the version from app/src/main/java/com/freeslide/Version.java" >&2
  exit 1
fi
NAME=freeslide-$VER_NAME-debug.apk

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "resources"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res/resources.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  "$OUT/res/resources.zip" \
  --java "$OUT/gen" \
  --min-sdk-version 30 --target-sdk-version 35 \
  --version-code "$VER_CODE" --version-name "$VER_NAME"

echo "java"
find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVAC" -nowarn -encoding UTF-8 -source 17 -target 17 -classpath "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

echo "dex"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --release --min-api 30 --lib "$ANDROID_JAR" --output "$OUT/dex" @"$OUT/classes.txt"
python3 tools/adddex.py "$OUT"

echo "sign"
# One keystore for the life of the app, so every build installs over the last one.
# It is deliberately outside the repo: a signing key in a public repo lets anyone publish an
# update that Android will accept as this app. Point FREESLIDE_KEYSTORE at it, or keep it at
# ../signing/freeslide.jks next to the checkout.
KEYSTORE="${FREESLIDE_KEYSTORE:-$PWD/../signing/freeslide.jks}"
if [ ! -f "$KEYSTORE" ]; then
  echo "no keystore at $KEYSTORE" >&2
  echo "make one once and keep it, then set FREESLIDE_KEYSTORE" >&2
  exit 1
fi
KS_ALIAS="${FREESLIDE_KEY_ALIAS:-androiddebugkey}"
keytool -list -keystore "$KEYSTORE" -storepass android 2>/dev/null | grep -q "$KS_ALIAS" || KS_ALIAS=freeslide
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias "$KS_ALIAS" --out "$OUT/$NAME" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/$NAME"

echo
echo "built build/$NAME"
ls -l "$OUT/$NAME"
