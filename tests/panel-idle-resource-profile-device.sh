#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
a(){ timeout 400 adb -s emulator-5554 "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
runner=$(python3 - <<'PY'
import xml.etree.ElementTree as E
r=E.parse('tests/shizuku-runtime/AndroidManifest.xml').getroot()
print(r.get('package')+'/'+r.find('instrumentation').get('{http://schemas.android.com/apk/res/android}name'))
PY
)
trap 'a shell logcat -d > diagnostics/idle-profile-last-log.txt || true' ERR
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
for key in window_animation_scale transition_animation_scale animator_duration_scale; do
    a shell settings put global "$key" 1
done
for f in build/profile-fixtures/profile*.apk build/emulator-fixture.apk; do a install --no-incremental -r "$f";done
for version in baseline candidate;do
    if [[ "$version" == baseline ]];then apk=build/emulator-perf-baseline.apk;else apk=build/emulator-app.apk;fi
    a uninstall "$pkg" >/dev/null 2>&1 || true
    daemon=$(a shell pidof edgeswitch_engine_server 2>/dev/null | tr -d '\r' || true)
    for pid in $daemon;do [[ "$pid" =~ ^[0-9]+$ ]] && a shell kill "$pid" || true;done
    python3 embedded-engine/smoke.py "$apk" unused unused --own-only --release
    a install --no-incremental -r build/emulator-saved-enable.apk
    a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
    a shell appops set "$pkg" GET_USAGE_STATS allow
    a shell input keyevent KEYCODE_HOME
    a shell am instrument -w -e idleFrameProfileTest true "$runner" | tee "diagnostics/idle-resource-$version.txt"
    grep -F 'PASS: closed panel canceled active entrance callbacks and settled idle CPU/memory was measured.' "diagnostics/idle-resource-$version.txt"
done
python3 - <<'PY'
import json
from pathlib import Path
all={}
for v in ('baseline','candidate'):
    text=Path(f'diagnostics/idle-resource-{v}.txt').read_text()
    rows=[json.loads(x.split('PROFILE_IDLE ',1)[1]) for x in text.splitlines() if 'PROFILE_IDLE {' in x]
    assert len(rows)==1,(v,rows)
    assert rows[0]['panel_closed'] and not rows[0]['entrance_callback_queued'],rows
    assert rows[0]['elapsed_ms']>=10000,rows
    all[v]=rows[0]
print('PROFILE_IDLE_COMPARISON '+json.dumps(all,sort_keys=True))
print('PROFILE_IDLE_PASS: native process CPU and PSS measurements after closure, with animation queue cancellation verified. Exploratory emulator results; not physical battery percentage.')
PY
