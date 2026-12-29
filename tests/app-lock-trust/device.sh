#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/app-lock-trust-logcat.txt || true' ERR
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install -r --no-streaming build/emulator-trust-app.apk
adb install -r --no-streaming build/emulator-trust-test.apk
adb shell locksettings set-pin 4826
adb shell am instrument -w -r za.co.edgeswitch.apptrusttest/za.co.edgeswitch.sidebar.AppLockTrustDeviceTest | tee diagnostics/app-lock-trust.txt
grep -F 'PASS: Android trusted-context settings gate' diagnostics/app-lock-trust.txt
