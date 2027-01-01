#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
echo "$APK_SHA  dist/EdgeSwitch-1.0.129.apk"|sha256sum -c
adb install --no-streaming build/emulator-app.apk
adb install --no-streaming build/emulator-fixture.apk
for fixture in build/profile-fixtures/*.apk; do adb install --no-streaming "$fixture"; done
adb install --no-streaming build/emulator-horizontal-simple.apk
adb shell appops set za.co.edgeswitch.sidebar SYSTEM_ALERT_WINDOW allow
adb shell wm size 1080x2400
adb logcat -c
adb shell am instrument -w -r -e singleMode "$MODE" -e singleBottom "$BOTTOM" za.co.edgeswitch.carouseltest/za.co.edgeswitch.sidebar.HorizontalSimpleDeviceTest | tee diagnostics/enter.txt
adb logcat -b crash -d > diagnostics/crash.txt || true
cat diagnostics/crash.txt
adb pull /sdcard/Android/data/za.co.edgeswitch.sidebar/files/horizontal-simple-failure.png diagnostics/failure.png || true
grep -F "PASS: independent physical Enter mode=$MODE bottomUp=$BOTTOM." diagnostics/enter.txt
grep -F "ENTER_PASS mode=$MODE bottomUp=$BOTTOM " diagnostics/enter.txt
grep -F 'INSTRUMENTATION_CODE: -1' diagnostics/enter.txt
