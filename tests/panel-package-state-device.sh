#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
a(){ timeout 840 adb -s emulator-5554 "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
runner=$(python3 - <<'PY'
import xml.etree.ElementTree as E
r=E.parse('tests/shizuku-runtime/AndroidManifest.xml').getroot()
print(r.get('package')+'/'+r.find('instrumentation').get('{http://schemas.android.com/apk/res/android}name'))
PY
)
trap 'a shell logcat -d > diagnostics/open-package-state-log.txt || true; a shell dumpsys window windows > diagnostics/open-package-state-windows.txt || true; a exec-out screencap -p > diagnostics/open-package-state.png || true' EXIT
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
for key in window_animation_scale transition_animation_scale animator_duration_scale; do a shell settings put global "$key" 1;done
for f in build/profile-fixtures/profile*.apk build/emulator-fixture.apk build/emulator-file-handler.apk build/emulator-saved-enable.apk;do
    a install --no-incremental -r "$f"
done
python3 embedded-engine/smoke.py build/emulator-app.apk unused unused --own-only --release
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_HOME
a shell am instrument -w -e openPackageStateTest true "$runner" | tee diagnostics/open-package-state.txt
grep -F 'PASS: open package state updates, frozen filter, scroll continuity and authoritative native launch.' diagnostics/open-package-state.txt
