#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
trap 'adb logcat -d -b crash > diagnostics/crash.txt || true; adb logcat -d -s AndroidRuntime:E > diagnostics/runtime.txt || true' EXIT
echo "$APK_SHA  dist/EdgeSwitch-1.0.124.apk"|sha256sum -c
if [[ "$GROUP" == signed-upgrade ]]; then
  adb install --no-streaming build/previous.apk
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=237 '
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  adb push dist/EdgeSwitch-1.0.124.apk /data/local/tmp/edgeswitch-new.apk
  adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$APK_SHA"
  size=$(stat -c%s dist/EdgeSwitch-1.0.124.apk)
  session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
  test -n "$session"
  adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
  adb shell pm install-commit "$session" | grep Success
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=238 '
  installed=$(adb shell pm path za.co.edgeswitch.sidebar | head -1 | tr -d '\r')
  adb shell sha256sum "${installed#package:}" | grep -F "$APK_SHA"
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  for i in $(seq 1 30); do
    adb shell dumpsys jobscheduler > diagnostics/update-jobs.txt
    if grep -F 'za.co.edgeswitch.sidebar.UpdateCheckJob' diagnostics/update-jobs.txt; then
      echo 'PASS exact original-signed 1.0.123 -> 1.0.124 upgrade, original hash and updater.'
      exit 0
    fi
    sleep 1
  done
  exit 1
else
  adb install --no-streaming build/emulator-app.apk
  adb install --no-streaming build/emulator-fixture.apk
  for fixture in build/profile-fixtures/*.apk; do adb install --no-streaming "$fixture"; done
  adb install --no-streaming build/emulator-horizontal-simple.apk
  adb shell appops set za.co.edgeswitch.sidebar SYSTEM_ALERT_WINDOW allow
  adb shell wm size 1080x2400
  adb logcat -c
  adb shell am instrument -w za.co.edgeswitch.carouseltest/za.co.edgeswitch.sidebar.HorizontalSimpleDeviceTest | tee diagnostics/horizontal-simple.txt
  for file in horizontal-simple.png horizontal-simple-before.png horizontal-simple-failure.png; do adb pull "/sdcard/Android/data/za.co.edgeswitch.sidebar/files/$file" "diagnostics/$file" || true; done
  grep -F 'PASS: real horizontal Simple panel, visible tabs, bottom search, actual horizontal swipe, bounded cards, search and original Simple orientation.' diagnostics/horizontal-simple.txt
fi
