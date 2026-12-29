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
trap 'adb shell wm size reset || true; adb shell locksettings clear --old 4826 || true; adb shell dumpsys activity activities >diagnostics/applock-integration-activities.txt || true; adb shell logcat -d >diagnostics/applock-integration-log.txt || true' EXIT
adb shell am instrument -w za.co.edgeswitch.app_lock_integration_test/za.co.edgeswitch.sidebar.AppLockIntegrationDeviceTest | tee diagnostics/applock-integration-device.txt
grep -F 'PASS: Android native preflight cancellation/success, exact launcher and advanced static shortcut, unprotected route, notification masking without deletion.' diagnostics/applock-integration-device.txt
