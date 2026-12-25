#!/usr/bin/env bash
# Runs the UI test on the connected device or emulator; screenshots go to shots/.
set -uo pipefail
APP=com.scrabblelens.app
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
OUT=$(adb shell am instrument -w $APP.debug.test/androidx.test.runner.AndroidJUnitRunner)
echo "$OUT"
rm -rf shots && adb pull /sdcard/Android/data/$APP.debug/files/shots shots

# The minified release build must at least start
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -W -n $APP/.MainActivity
sleep 5
adb exec-out screencap -p > shots/7-release.png
RUNNING=$(adb shell pidof $APP)
adb logcat -d -s AndroidRuntime:E | head -60
grep -q '^OK (' <<< "$OUT" || { echo "::error::UI test failed"; exit 1; }
[ -n "$RUNNING" ] || { echo "::error::The release build crashed at start"; exit 1; }
