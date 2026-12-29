#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
adb uninstall "$pkg" >/dev/null 2>&1 || true
adb install --no-streaming build/emulator-app.apk
adb install -r --no-streaming build/emulator-fixture.apk
adb install -r --no-streaming build/emulator-app-lock-integration.apk
adb shell wm size 1080x2400
# Capture live logs even if the emulator becomes unreachable before cleanup.
adb logcat -v threadtime >diagnostics/applock-integration-log.txt 2>&1 &
logger=$!
cleanup() {
  timeout 10s adb shell dumpsys activity activities >diagnostics/applock-integration-activities.txt || true
  timeout 10s adb shell dumpsys window >diagnostics/applock-integration-window.txt || true
  kill "$logger" 2>/dev/null || true
  wait "$logger" 2>/dev/null || true
  timeout 10s adb shell wm size reset || true
  timeout 10s adb shell locksettings clear --old 4826 || true
}
trap cleanup EXIT
adb shell am instrument -w za.co.edgeswitch.app_lock_integration_test/za.co.edgeswitch.sidebar.AppLockIntegrationDeviceTest | tee diagnostics/applock-integration-device.txt
grep -F 'PASS: Android native preflight cancellation/success, exact launcher and advanced static shortcut, unprotected route, notification masking without deletion.' diagnostics/applock-integration-device.txt
