#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
echo "$APK_SHA  dist/EdgeSwitch-1.0.122.apk"|sha256sum -c
if [[ "$GROUP" == signed-upgrade ]]; then
  adb install --no-streaming build/previous.apk
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=235 '
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  adb push dist/EdgeSwitch-1.0.122.apk /data/local/tmp/edgeswitch-new.apk
  adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$APK_SHA"
  size=$(stat -c%s dist/EdgeSwitch-1.0.122.apk)
  session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
  test -n "$session"
  adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
  adb shell pm install-commit "$session" | grep Success
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=236 '
  installed=$(adb shell pm path za.co.edgeswitch.sidebar | head -1 | tr -d '\r')
  adb shell sha256sum "${installed#package:}" | grep -F "$APK_SHA"
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  for i in $(seq 1 30); do
    adb shell dumpsys jobscheduler > diagnostics/update-jobs.txt
    if grep -F 'za.co.edgeswitch.sidebar.UpdateCheckJob' diagnostics/update-jobs.txt; then
      echo 'PASS exact original-signed 1.0.121 -> 1.0.122 upgrade, original hash and updater.'
      exit 0
    fi
    sleep 1
  done
  exit 1
else
  adb install --no-streaming build/emulator-app.apk
  adb install --no-streaming build/emulator-app-lock-controls.apk
  adb shell wm size 1080x2400
  adb shell am instrument -w -e passwordOnly true za.co.edgeswitch.app_lock_controls_test/za.co.edgeswitch.sidebar.AppLockControlsDeviceTest | tee diagnostics/password-ui.txt
  grep -F 'PASS: custom App Lock password setup, wrong password refusal, controls authentication and return to phone credentials; Advanced browser navigation verified.' diagnostics/password-ui.txt
fi
