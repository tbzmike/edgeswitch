#!/usr/bin/env bash
# Disposable emulator only. No physical-device credentials or other account data.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 60 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d -s ActivityTaskManager:I ActivityManager:I AndroidRuntime:E > diagnostics/app-lock-logcat.txt || true; a shell dumpsys activity activities > diagnostics/app-lock-activities.txt || true; a shell dumpsys accessibility > diagnostics/app-lock-accessibility.txt || true; a shell dumpsys window > diagnostics/app-lock-windows.txt || true' ERR
a install -r --no-streaming build/emulator-app.apk
a install -r --no-streaming build/emulator-app-lock-fixture.apk
a install -r --no-streaming build/emulator-app-lock-probe.apk
a shell wm size 1080x2400
# Instrumentation configures emulator credential and binds services after process startup.
timeout "${CORE_TIMEOUT:-360}" "$adb" -s "$ev" shell am instrument -w -r -e group "${CORE_GROUP:-all}" za.co.edgeswitch.applocktest/.LockDeviceTest | tee diagnostics/app-lock-results.txt
grep -F 'PASS:' diagnostics/app-lock-results.txt
a shell locksettings clear --old 4826 || true
a shell wm size reset || true
