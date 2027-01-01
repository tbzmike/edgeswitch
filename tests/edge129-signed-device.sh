#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
echo "$APK_SHA  dist/EdgeSwitch-1.0.129.apk"|sha256sum -c
if [[ "$GROUP" == signed-upgrade ]]; then
  adb install --no-streaming build/previous.apk
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=241 '
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  adb push dist/EdgeSwitch-1.0.129.apk /data/local/tmp/edgeswitch-new.apk
  adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$APK_SHA"
  size=$(stat -c%s dist/EdgeSwitch-1.0.129.apk)
  session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
  test -n "$session"
  adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
  adb shell pm install-commit "$session" | grep Success
  adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=243 '
  installed=$(adb shell pm path za.co.edgeswitch.sidebar | head -1 | tr -d '\r')
  adb shell sha256sum "${installed#package:}" | grep -F "$APK_SHA"
  adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
  for i in $(seq 1 30); do
    adb shell dumpsys jobscheduler > diagnostics/update-jobs.txt
    if grep -F 'za.co.edgeswitch.sidebar.UpdateCheckJob' diagnostics/update-jobs.txt; then
      echo 'PASS exact original-signed 1.0.127 -> 1.0.129 upgrade, original hash and updater.'
      exit 0
    fi
    sleep 1
  done
  exit 1
elif [[ "$GROUP" == password-payload ]]; then
  adb install --no-streaming build/emulator-app.apk
  adb install --no-streaming build/emulator-app-lock-controls.apk
  adb shell wm size 1080x2400
  adb shell am instrument -w -e passwordOnly true za.co.edgeswitch.app_lock_controls_test/za.co.edgeswitch.sidebar.AppLockControlsDeviceTest | tee diagnostics/password-ui.txt
  grep -F 'PASS: custom App Lock password setup, wrong password refusal, controls authentication and return to phone credentials; Advanced browser navigation verified.' diagnostics/password-ui.txt
elif [[ "$GROUP" == style-group-payload ]]; then
  adb install --no-streaming build/emulator-app.apk
  adb install --no-streaming build/emulator-app-lock-controls.apk
  adb install --no-streaming build/emulator-fixture.apk
  adb shell wm size 1080x2400
  adb shell am instrument -w -e styleGroupOnly true za.co.edgeswitch.app_lock_controls_test/za.co.edgeswitch.sidebar.AppLockControlsDeviceTest | tee diagnostics/style-group-ui.txt
  adb shell uiautomator dump /sdcard/group-window.xml || true
  adb pull /sdcard/group-window.xml diagnostics/group-window.xml || true
  adb exec-out screencap -p > diagnostics/group-screen.png || true
  grep -F 'PASS: local lock-screen theme and user-selected background, authenticated exact group unlock and screen-off relock.' diagnostics/style-group-ui.txt
elif [[ "$GROUP" == horizontal-payload ]]; then
  adb install --no-streaming build/emulator-app.apk
  adb install --no-streaming build/emulator-fixture.apk
  for fixture in build/profile-fixtures/*.apk; do adb install --no-streaming "$fixture"; done
  adb install --no-streaming build/emulator-horizontal-simple.apk
  adb shell appops set za.co.edgeswitch.sidebar SYSTEM_ALERT_WINDOW allow
  adb shell wm size 1080x2400
  adb logcat -c
  adb shell am instrument -w -r za.co.edgeswitch.carouseltest/za.co.edgeswitch.sidebar.HorizontalSimpleDeviceTest | tee diagnostics/horizontal-simple.txt
  for file in horizontal-simple.png horizontal-simple-before.png horizontal-simple-failure.png; do adb pull "/sdcard/Android/data/za.co.edgeswitch.sidebar/files/$file" "diagnostics/$file" || true; done
  adb logcat -b crash -d > diagnostics/horizontal-crash.txt || true
  cat diagnostics/horizontal-crash.txt
  grep -F 'PASS: physical Enter launches the first ranked actual result across all four modes, both vertical search orders, with multiple distinct matches.' diagnostics/horizontal-simple.txt
  [[ "$(grep -Fc 'ENTER_PASS mode=' diagnostics/horizontal-simple.txt)" == 8 ]]
  grep -F 'PASS: real horizontal Simple panel, visible tabs, bottom search, actual horizontal swipe, bounded cards, horizontal search and four-mode shortcut cycle.' diagnostics/horizontal-simple.txt
  grep -F 'INSTRUMENTATION_CODE: -1' diagnostics/horizontal-simple.txt
elif [[ "$GROUP" == catalogue-payload ]]; then
  adb install --no-streaming build/emulator-app.apk
  adb install --no-streaming build/emulator-app-lock-controls.apk
  adb install --no-streaming build/emulator-fixture.apk
  adb shell wm size 1080x2400
  adb shell am instrument -w -r -e catalogueOnly true za.co.edgeswitch.app_lock_controls_test/za.co.edgeswitch.sidebar.AppLockControlsDeviceTest | tee diagnostics/catalogue-ui.txt
  grep -F 'PASS: Advanced installed package and declared activity catalogue, search, disabled apps, protected read-only, ordinary rule selection.' diagnostics/catalogue-ui.txt
  grep -F 'PASS: parent expansion, long-press and checkbox multi-selection, no target launch, actual exact selected activity authentication and cancellation.' diagnostics/catalogue-ui.txt
  grep -F 'INSTRUMENTATION_CODE: -1' diagnostics/catalogue-ui.txt
else
  echo "Unknown runtime group"; exit 1
fi
