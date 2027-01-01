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
adb install -r --no-incremental build/emulator-fixture.apk
adb install -r --no-incremental build/emulator-saved-enable.apk
adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
adb shell svc power stayon true
adb shell wm dismiss-keyguard
adb shell wm size 1080x2400
trap 'adb shell dumpsys activity activities > diagnostics/tab-swipe-tasks.txt || true; adb shell dumpsys window windows > diagnostics/tab-swipe-windows.txt || true; adb exec-out screencap -p > diagnostics/tab-swipe.png || true; adb shell logcat -d > diagnostics/tab-swipe-log.txt || true' EXIT
adb shell am instrument -w -e panelTabSwipeTest true "$runner" | tee diagnostics/tab-swipe.txt
grep -F 'PASS: real sparse floating panel blank-body tab swipes, card and scroll isolation.' diagnostics/tab-swipe.txt
