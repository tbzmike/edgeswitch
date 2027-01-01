#!/usr/bin/env bash
set -Eeuo pipefail
mkdir -p diagnostics
pkg=za.co.edgeswitch.sidebar
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
for version in baseline candidate; do
  if [[ "$version" == baseline ]]; then apk=build/emulator-perf-baseline.apk; else apk=build/emulator-app.apk; fi
  adb uninstall "$pkg" >/dev/null 2>&1 || true
  adb install --no-incremental -r "$apk"
  adb install --no-incremental -r build/emulator-fixture.apk
  adb install --no-incremental -r build/emulator-saved-enable.apk
  adb shell am instrument -w -r -e idleAuditTest true za.co.edgeswitch.shizukutest/.DirectTest | tee "diagnostics/idle-audit-$version.txt"
  grep -F "PASS: actual idle service subscriptions and synthetic event-burst report-write audit." "diagnostics/idle-audit-$version.txt"
  adb uninstall "$pkg"
done
python3 - <<'PYCODE'
import re
rows=[]
for v in ('baseline','candidate'):
 s=open('diagnostics/idle-audit-'+v+'.txt').read()
 row=re.search(r'IDLE_AUDIT version=(\S+) event_types=(\d+) paused_observers=(\d+) quiet_cpu_ms=(\d+) quiet_named_wakelocks_before=(\d+) quiet_named_wakelocks_after=(\d+) synthetic_events=(\d+) passive_report_writes=(\d+)',s)
 assert row,v
 rows.append(row.groups())
old,new=rows
assert old[0]=='1.0.109' and new[0]=='1.0.110'
assert int(old[1])>0 and int(new[1])==0
assert (old[2],new[2])==('1','0')
assert int(new[7])<int(old[7])
print('PASS: measured old/new real idle event subscriptions, paused observer and synthetic-burst preference writes; CPU/wake-lock snapshots are exploratory, not physical battery usage.')
print('Baseline',old)
print('Candidate',new)
PYCODE
