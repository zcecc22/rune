#!/usr/bin/env bash
# Types on the shrunk build, on the connected emulator (never your phone: this uninstalls Rune).
set -euo pipefail
cd "$(dirname "$0")/.."

[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]] \
    || { echo "not an emulator: refusing to run, this uninstalls Rune" >&2; exit 1; }

./gradlew --no-daemon assembleRelease assembleReleaseAndroidTest -Prune.testShrunk -Prune.allowDebugSignedRelease=true
adb uninstall xyz.frentzel.rune > /dev/null 2>&1 || true
adb install app/build/outputs/apk/release/app-release.apk
adb install app/build/outputs/apk/androidTest/release/app-release-androidTest.apk
adb logcat -b crash -c || true

result=$(adb shell am instrument -w xyz.frentzel.rune.test/xyz.frentzel.rune.DeviceTest)
echo "$result"
# am succeeds whatever happened, so look for what the test says at its end.
grep -q 'typed=passed' <<< "$result" || { adb logcat -d -b crash | tail -n 80; exit 1; }

# Android 10 and later invent a drawer icon for an app with a launcher activity, so there must be none.
launcher=$(adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER)
if grep -q xyz.frentzel.rune <<< "$launcher"; then echo "Rune has an icon in the drawer" >&2; exit 1; fi

adb uninstall xyz.frentzel.rune.test
adb uninstall xyz.frentzel.rune
