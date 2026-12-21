#!/usr/bin/env bash
# Standalone run after the signed-emulator fixture install. Synthetic notifications only.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 160 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d -s AndroidRuntime:E EdgeSwitchDirect:V > diagnostics/notification-previews.log || true' ERR
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
for apk in emulator-app emulator-fixture emulator-saved-enable; do
    a install --no-incremental -r "build/$apk.apk"
done
a shell am instrument -w -r -e notificationPreviewsTest true za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/notification-previews.txt
grep -F 'PASS: notification preview access, badges, app isolation, and Compact and Full modes.' diagnostics/notification-previews.txt
