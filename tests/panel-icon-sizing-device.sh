#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
pkg=za.co.edgeswitch.sidebar
runner=$(python3 - <<'PY'
import xml.etree.ElementTree as E
r=E.parse('tests/shizuku-runtime/AndroidManifest.xml').getroot()
print(r.get('package')+'/'+r.find('instrumentation').get('{http://schemas.android.com/apk/res/android}name'))
PY
)
adb shell svc power stayon true
adb shell wm dismiss-keyguard
adb shell wm size 1080x2400
for version in baseline candidate; do
  if [[ "$version" == baseline ]];then apk=build/emulator-perf-baseline.apk;strict=false;else apk=build/emulator-app.apk;strict=true;fi
  adb uninstall "$pkg" >/dev/null 2>&1 || true
  adb install --no-streaming "$apk"
  adb install -r --no-streaming build/emulator-fixture.apk
  adb install -r --no-streaming build/emulator-saved-enable.apk
  adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
  adb shell am instrument -w -e iconSizingTest true -e strictIconSizing "$strict" "$runner" | tee "diagnostics/panel-icon-$version.txt"
  grep -F 'PASS: actual panel icon sizing measurements in Full, Compact and Simple.' "diagnostics/panel-icon-$version.txt"
  adb shell am force-stop "$pkg"
done
grep -F 'ICON_SIZE' diagnostics/panel-icon-candidate.txt
grep -F 'ICON_REOPEN' diagnostics/panel-icon-candidate.txt
