#!/usr/bin/env bash
set -Eeuo pipefail
pkg=za.co.edgeswitch.sidebar
a(){ timeout 95 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d > diagnostics/panel-entrance.log; a shell dumpsys window windows > diagnostics/entrance-windows.txt' ERR
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
for key in window_animation_scale transition_animation_scale animator_duration_scale; do
  a shell settings put global "$key" 0
done
a install -r --no-incremental build/emulator-app.apk
a install -r --no-incremental build/emulator-panel-entrance.apk
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell am instrument -w za.co.edgeswitch.entrancetest/za.co.edgeswitch.sidebar.PanelEntranceInstrumentation | tee diagnostics/entrance-test.txt
grep -F 'PASS: independent panel motion at system scale 0' diagnostics/entrance-test.txt
