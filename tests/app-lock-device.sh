#!/usr/bin/env bash
# Disposable emulator only. No physical-device credentials or other account data.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 60 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d -s AndroidRuntime:E > diagnostics/app-lock-logcat.txt || true; a shell dumpsys activity activities > diagnostics/app-lock-activities.txt || true' ERR
a install -r build/emulator-app.apk
a install -r build/emulator-app-lock-fixture.apk
a install -r build/emulator-app-lock-probe.apk
a shell locksettings set-pin 4826
a shell settings put secure enabled_accessibility_services za.co.edgeswitch.sidebar/za.co.edgeswitch.sidebar.AppLockService:za.co.edgeswitch.sidebar/za.co.edgeswitch.sidebar.AppLockScreenService
a shell settings put secure accessibility_enabled 1
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard || true
a shell input text 4826 || true
a shell input keyevent KEYCODE_ENTER
a shell am instrument -w -r za.co.edgeswitch.applocktest/.LockDeviceTest | tee diagnostics/app-lock-results.txt
grep -F 'PASS: authenticated App Lock settings' diagnostics/app-lock-results.txt
a shell locksettings clear --old 4826 || true
