#!/usr/bin/env bash
# Builds Cozy Screensaver + Cozy Home and installs them on an Android TV over ADB.
# Usage: TV=<tv-ip>:5555 bash build.sh
# Everything it downloads stays in ./.sdk (gitignored). Run from this folder: bash build.sh
set -euo pipefail
cd "$(dirname "$0")"
TV="${TV:?set TV to the TV address, e.g. TV=192.168.1.50:5555 bash build.sh}"
SDK="$PWD/.sdk"; mkdir -p "$SDK" build
OS=$( [ "$(uname)" = Darwin ] && echo macosx || echo linux )
get() { [ -e "$SDK/$2" ] || { echo "downloading $1"; curl -sSfL -o "$SDK/$1" "https://dl.google.com/android/repository/$1" || { rm -f "$SDK/$1"; exit 1; }; (cd "$SDK" && unzip -q "$1" && rm "$1"); }; }
get "build-tools_r34-$OS.zip" android-14
get platform-29_r05.zip android-10
PT=$( [ "$OS" = macosx ] && echo darwin || echo linux )
get "platform-tools-latest-$PT.zip" platform-tools
BT="$SDK/android-14"; JAR="$SDK/android-10/android.jar"; ADB="$SDK/platform-tools/adb"
# Java: Android Studio's bundled one if there is no javac on the PATH
if ! command -v javac >/dev/null; then
  for j in "/Applications/Android Studio.app/Contents/jbr/Contents/Home" "$(/usr/libexec/java_home 2>/dev/null || true)"; do
    [ -x "$j/bin/javac" ] && export PATH="$j/bin:$PATH" && break
  done
fi
command -v javac >/dev/null || { echo "No Java found. Install one with: brew install openjdk@17"; exit 1; }

rm -rf build/* && mkdir -p build/classes build/dex
"$BT/aapt2" link -o build/base.apk --manifest AndroidManifest.xml -I "$JAR" --min-sdk-version 21 --target-sdk-version 29
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -d build/classes $(find src -name '*.java')
"$BT/d8" --min-api 21 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk && (cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
# signing key: made once on this computer, never committed (.sdk/ is gitignored)
umask 077
[ -f "$SDK/keystore.pass" ] || head -c 18 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' >"$SDK/keystore.pass"
KSPASS="$(cat "$SDK/keystore.pass")"
[ -f "$SDK/cozy.keystore" ] || keytool -genkeypair -keystore "$SDK/cozy.keystore" -storepass "$KSPASS" -keypass "$KSPASS" \
  -alias cozy -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Cozy Screensaver" >/dev/null 2>&1
"$BT/apksigner" sign --ks "$SDK/cozy.keystore" --ks-pass "pass:$KSPASS" --key-pass "pass:$KSPASS" \
  --out build/CozyScreensaver.apk build/aligned.apk
umask 022
echo "built build/CozyScreensaver.apk"

"$ADB" connect "$TV" >/dev/null
"$ADB" -s "$TV" install -r build/CozyScreensaver.apk
"$ADB" -s "$TV" shell settings put secure screensaver_components com.omid.cozysaver/.CozyDream
"$ADB" -s "$TV" shell settings put secure screensaver_enabled 1
"$ADB" -s "$TV" shell cmd package set-home-activity com.omid.cozysaver/.HomeActivity
"$ADB" -s "$TV" shell input keyevent KEYCODE_HOME
echo "Cozy Screensaver and Cozy Home installed and selected on the TV."
