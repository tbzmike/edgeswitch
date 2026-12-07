#!/usr/bin/env bash
# Use only against a disposable Android 15/16 emulator.
set -euo pipefail
adb=${ADB:-adb}
ev=${EV:-emulator-5554}
a() { timeout 30 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
api=$(a shell getprop ro.build.version.sdk | tr -d '\r')
[[ "$api" == 35 || "$api" == 36 ]]
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm enable --user 0 "$fixture"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
wait_for() {
  for i in $(seq 1 15); do
    if "$@"; then return 0; fi
    sleep 1
  done
  return 1
}
panel_visible() { a shell dumpsys window windows | grep -F 'EdgeSwitch panel' >/dev/null; }
wait_for panel_visible
dump() {
  a shell rm -f /sdcard/edgeswitch-fuzzy.xml
  a shell uiautomator dump /sdcard/edgeswitch-fuzzy.xml >/dev/null
  a exec-out cat /sdcard/edgeswitch-fuzzy.xml
}
xy() {
  dump | python3 -c '
import re, sys, xml.etree.ElementTree as ET
for n in ET.parse(sys.stdin).iter("node"):
    if sys.argv[1] in (n.get("text"), n.get("content-desc")):
        x, y, right, bottom=map(int,re.findall(r"\d+",n.get("bounds")))
        if right>x and bottom>y:
            print((x+right)//2,(y+bottom)//2)
            break
else:
    sys.exit(1)
' "$1"
}
pt=$(wait_for xy 'Search apps & settings')
a shell input tap $pt
a shell input text 'Edge%sTset%sApp'
wait_for xy 'Edge Test App'
a shell input keyevent KEYCODE_ENTER
fixture_active() {
  a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$fixture" >/dev/null
}
wait_for fixture_active
echo 'PASS: EdgeSwitch panel found Edge Test App for Edge Tset App; Enter launched the fixture.'

