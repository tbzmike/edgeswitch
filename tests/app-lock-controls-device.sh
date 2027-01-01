#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
adb uninstall "$pkg" >/dev/null 2>&1 || true
adb install --no-streaming build/emulator-app.apk
adb install -r --no-streaming build/emulator-app-lock-controls.apk
args=()
if [[ "${TEST_APP_LOCK_BACKUP:-0}" == 1 || "${TEST_APP_LOCK_BACKUP_ONLY:-0}" == 1 ]]; then
  adb install -r --no-streaming build/emulator-fixture.apk
  args=(-e backupTest true)
fi
if [[ "${TEST_APP_LOCK_BACKUP_ONLY:-0}" == 1 ]]; then args=(-e backupOnly true);fi
adb shell wm size 1080x2400
trap 'adb shell wm size reset || true; adb shell locksettings clear --old 4826 || true; adb shell dumpsys appwidget >diagnostics/applock-controls-widgets.txt || true; adb shell dumpsys activity activities >diagnostics/applock-controls-activities.txt || true; adb shell logcat -d >diagnostics/applock-controls-log.txt || true' EXIT
adb shell am instrument -w "${args[@]}" za.co.edgeswitch.app_lock_controls_test/za.co.edgeswitch.sidebar.AppLockControlsDeviceTest | tee diagnostics/applock-controls-device.txt
if [[ "${TEST_APP_LOCK_BACKUP_ONLY:-0}" != 1 ]]; then
  grep -F 'PASS: actual native PIN, auth cancellation, temporary screen-off suspension, bounded local history, protected tile and launcher widget.' diagnostics/applock-controls-device.txt
fi
if [[ "${TEST_APP_LOCK_BACKUP:-0}" == 1 || "${TEST_APP_LOCK_BACKUP_ONLY:-0}" == 1 ]]; then
  grep -F 'PASS: native-authenticated SAF export and validated merge, cancellation, invalid rules and preserved settings.' diagnostics/applock-controls-device.txt
fi
