#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
runner=$(python3 - <<'PY'
import xml.etree.ElementTree as E
r=E.parse('tests/shizuku-runtime/AndroidManifest.xml').getroot()
print(r.get('package')+'/'+r.find('instrumentation').get('{http://schemas.android.com/apk/res/android}name'))
PY
)
python3 embedded-engine/smoke.py build/emulator-app.apk unused unused --own-only --release
for fixture in build/profile-fixtures/profile*.apk; do adb install -r --no-incremental "$fixture"; done
adb install -r --no-incremental build/emulator-fixture.apk
adb install -r --no-incremental build/emulator-saved-enable.apk
adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
adb shell svc power stayon true
adb shell wm dismiss-keyguard
adb shell wm size 1080x2400
trap 'timeout 30 adb shell dumpsys activity activities > diagnostics/dense-card-tab-swipe-tasks.txt || true; timeout 30 adb shell dumpsys window windows > diagnostics/dense-card-tab-swipe-windows.txt || true; timeout 30 adb exec-out screencap -p > diagnostics/dense-card-tab-swipe.png || true; timeout 40 adb shell logcat -d > diagnostics/dense-card-tab-swipe-log.txt || true' EXIT
timeout 720 adb shell am instrument -w -e denseCardTabSwipeTest true -e denseCardMode "${DENSE_CARD_MODE:--1}" "$runner" | tee diagnostics/dense-card-tab-swipe.txt
grep -F 'PASS: actual dense Recents card body tab swipes, green close, scroll, tap, long press and child controls.' diagnostics/dense-card-tab-swipe.txt
