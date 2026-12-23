#!/usr/bin/env bash
# Run on an Android test device: ANDROID_SERIAL=... bash tests/home-dismiss-device.sh app.apk
set -euo pipefail
p=za.co.edgeswitch.sidebar
a(){ timeout 45 adb "$@"; }
wait_until(){
  for i in $(seq 1 16); do if "$@"; then return 0; fi; sleep 1; done
  echo "FAIL: $*"; return 1
}
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel' >/dev/null; }
ime(){ a shell dumpsys input_method | grep -F 'mInputShown=true' >/dev/null; }
handle(){ a shell dumpsys window windows | grep -F 'EdgeSwitch handle' >/dev/null; }
service(){ a shell dumpsys activity services "$p" | grep -F 'SidebarService' >/dev/null; }
open(){ a shell am start -W -a "$p.action.OPEN_SEARCH" -n "$p/.OpenSearchActivity"; wait_until panel; }
transient_closed(){ ! panel && ! ime && ! handle && ! service; }
persistent_closed(){ ! panel && ! ime && handle && service; }
a install --no-incremental -r "$1"
a shell cmd appops set "$p" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell settings put secure show_ime_with_hard_keyboard 1
a shell am force-stop "$p"
a shell input keyevent KEYCODE_HOME
open
wait_until ime
a shell input keyevent KEYCODE_HOME
wait_until transient_closed
echo "PASS: Home dismissed keyboard and temporary search service without leaving a handle"
a shell am start -W -n "$p/.MainActivity"
a shell uiautomator dump /sdcard/es-home-dismiss-ui.xml >/dev/null
tap=$(a shell cat /sdcard/es-home-dismiss-ui.xml | python3 -c 'import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.stdin).iter("node"):
    if node.get("text") == "Start EdgeSwitch":
        x,y,r,b = [int(i) for i in re.findall(r"\d+",node.get("bounds"))]
        print((x+r)//2,(y+b)//2); break
else:
    raise SystemExit("Sidebar start control was not visible")')
a shell input tap $tap
wait_until handle
a shell input keyevent KEYCODE_HOME
open
wait_until ime
a shell input keyevent KEYCODE_HOME
wait_until persistent_closed
echo "PASS: Home dismissed keyboard and search while keeping the enabled sidebar handle"
