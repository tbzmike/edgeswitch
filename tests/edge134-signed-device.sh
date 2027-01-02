#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
echo "$APK_SHA  dist/EdgeSwitch-1.0.134.apk"|sha256sum -c
if [[ "$GROUP" == signed-upgrade ]]; then
  adb install --no-streaming build/previous.apk
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=247 '
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  adb push dist/EdgeSwitch-1.0.134.apk /data/local/tmp/edgeswitch-new.apk
  adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$APK_SHA"
  size=$(stat -c%s dist/EdgeSwitch-1.0.134.apk)
  session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
  test -n "$session"
  adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
  adb shell pm install-commit "$session" | grep Success
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=248 '
  installed=$(adb shell pm path za.co.edgeswitch.sidebar | head -1 | tr -d '\r')
  adb shell sha256sum "${installed#package:}" | grep -F "$APK_SHA"
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  for i in $(seq 1 30); do
    adb shell dumpsys jobscheduler > diagnostics/update-jobs.txt
    if grep -F 'za.co.edgeswitch.sidebar.UpdateCheckJob' diagnostics/update-jobs.txt; then
      echo 'PASS exact original-signed 1.0.133 -> 1.0.134 upgrade, original hash and updater.'
      exit 0
    fi
    sleep 1
  done
  exit 1
elif [[ "$GROUP" == signed-shell ]]; then
  bash tests/local-shell/signed-presets.sh
else
  echo "Unknown runtime group"; exit 1
fi
