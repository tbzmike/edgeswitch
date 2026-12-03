#!/usr/bin/env bash
# Only use with a disposable Android 16 emulator. Changes overlay and developer settings.
set -euo pipefail
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 25 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
api=$(a shell getprop ro.build.version.sdk | tr -d "\r")
[[ "$api" == 35 || "$api" == 36 ]]
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm enable --user 0 "$fixture"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell settings put global development_settings_enabled 1
a shell am start -n "$pkg/.MainActivity"
scratch=$(mktemp)
trap 'rm -f "$scratch"' EXIT
xy(){
 local i
 for i in 1 2; do
  a shell rm -f /sdcard/edgeswitch-input.xml
  if a shell uiautomator dump /sdcard/edgeswitch-input.xml >/dev/null 2>&1; then break; fi
 done
 a exec-out cat /sdcard/edgeswitch-input.xml > "$scratch"
 python3 - "$scratch" "$1" <<'PY2'
import sys, re, xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter('node'):
    if sys.argv[2] in (n.get('text'),n.get('content-desc')):
        x,y,X,Y=map(int,re.findall(r'\d+',n.get('bounds')))
        if X>x and Y>y:
            print((x+X)//2,(y+Y)//2)
            break
else:
    sys.exit('Not visible: '+sys.argv[2])
PY2
}
tap(){ local pt; pt=$(xy "$1"); a shell input tap $pt; }
tap 'Start sidebar'
sleep 2
read -r beforeX beforeY <<<"$(xy 'Open EdgeSwitch sidebar')"
a shell input draganddrop "$beforeX" "$beforeY" 45 "$((beforeY+220))" 450
sleep 1
read -r afterX afterY <<<"$(xy 'Open EdgeSwitch sidebar')"
[[ $afterX -lt $beforeX && $afterY -gt $((beforeY+50)) ]]
echo 'Long press and drag: changed edge and vertical position.'
a shell input tap "$afterX" "$afterY"
tap 'Search apps & settings'
a shell input text 'Edge%sTest%sApp'
xy 'Edge Test App'
a shell input keyevent KEYCODE_ENTER
sleep 2
a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$fixture"
echo 'Physical Enter opened the top app result.'
a shell input tap "$afterX" "$afterY"
tap 'Search apps & settings'
a shell input text 'Wireless%sdebugging'
xy 'Wireless debugging'
a shell input keyevent KEYCODE_ENTER
sleep 2
a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F 'com.android.settings'
echo 'Developer feature result opened Android Settings.'
