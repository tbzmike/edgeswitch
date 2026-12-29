#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
probe=za.co.edgeswitch.runtimefixture
# Discover instrumentation component directly from fixture manifest.
runner=$(python3 - <<'PY'
import xml.etree.ElementTree as ET
r=ET.parse('tests/shizuku-runtime/AndroidManifest.xml').getroot()
print(r.get('package')+'/'+r.find('instrumentation').get('{http://schemas.android.com/apk/res/android}name'))
PY
)
adb shell svc power stayon true
adb shell wm dismiss-keyguard
for version in baseline candidate; do
  if [[ "$version" == baseline ]]; then apk=build/emulator-perf-baseline.apk; else apk=build/emulator-app.apk; fi
  adb uninstall "$pkg" >/dev/null 2>&1 || true
  adb install --no-streaming "$apk"
  adb install -r --no-streaming build/emulator-saved-enable.apk
  adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
  adb shell am instrument -w -e panelPerformanceTest true "$runner" | tee "diagnostics/panel-perf-$version.txt"
  grep -F 'PASS: actual floating panel stress with 1000 launch and 1000 web history entries.' "diagnostics/panel-perf-$version.txt"
  adb shell am force-stop "$pkg"
done
python3 - <<'PY'
import re
data={}
for v in ('baseline','candidate'):
 s=open('diagnostics/panel-perf-'+v+'.txt').read()
 values={int(m):int(n) for m,n in re.findall(r'PANEL_PERF mode=(\d) .*?median_ms=(\d+)',s)}
 assert set(values)=={0,1,2},values
 data[v]=values
for m in range(3):
 old,new=data['baseline'][m],data['candidate'][m]
 print(f'Mode {m}: baseline {old} ms, candidate {new} ms')
 # Scheduling noise on virtual hardware is real; prevent a material regression.
 assert new <= old*1.5+150,(m,old,new)
PY
