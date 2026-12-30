#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 45 adb "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a install -r --no-incremental build/emulator-app.apk
a install -r --no-incremental build/emulator-fixture.apk
a shell pm clear "$pkg"
a shell pm enable --user 0 "$fixture"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
mkdir -p diagnostics
dump(){
  a shell uiautomator dump /sdcard/edgeswitch-refine.xml >/dev/null
  a exec-out cat /sdcard/edgeswitch-refine.xml
}
xy(){
  dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if sys.argv[1] in (n.get("text"),n.get("content-desc")) and n.get("enabled")=="true":
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>x and b>y:
   print((x+r)//2,(y+b)//2)
   break
else:sys.exit(1)
' "$1"
}
wait_for(){
 for i in $(seq 1 24); do
  if "$@"; then return 0; fi
  sleep 1
 done
 return 1
}
trap 'dump > diagnostics/refined-search-ui.xml || true; a logcat -d > diagnostics/refined-search-log.txt || true' ERR
# The published feature cache is deliberately full-refresh only.
wait_for xy "Refresh EdgeSwitch data" >/dev/null
a shell input tap $(xy "Refresh EdgeSwitch data")
sleep 2
a shell input tap $(wait_for xy "Search apps & settings")
a shell input text 'settings:%scalibration%soptions'
a shell input keyevent KEYCODE_BACK
a shell input tap $(wait_for xy "Calibration options · Edge Test App")
wait_for xy "Exact calibration settings opened" >/dev/null
echo 'PASS: settings-scoped search refreshed a published activity and opened the exact feature, not the parent app.'
