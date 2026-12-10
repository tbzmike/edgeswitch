#!/usr/bin/env bash
# Disposable Android emulator only.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edge-panel-qa.xml >/dev/null && a exec-out cat /sdcard/edge-panel-qa.xml; }
trap 'dump > diagnostics/panel-qa-ui.xml || true; a shell dumpsys window windows > diagnostics/panel-qa-windows.txt || true; a shell logcat -d -s AndroidRuntime:E > diagnostics/panel-qa-crash.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if sys.argv[1]==n.get("content-desc") or (sys.argv[1]==n.get("text") and n.get("class")!="android.widget.EditText"):
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>x and b>y:
   print((x+r)//2,(y+b)//2);break
else:sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){ for _ in {1..10}; do if xy "$1"; then return; fi; sleep .5; done; echo "Missing: $1" >&2; return 1; }
tap(){ local p;p=$(waitxy "$1");a shell input tap $p; }
launch(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; }
query(){ tap 'Search apps & settings'; a shell input text "$1"; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell pm enable --user 0 "$fixture"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
launch
query 'Edge%sTest%sApp'
tap 'Hide keyboard'
read -r x y <<<"$(waitxy 'Edge Test App')"
a shell input swipe "$x" "$y" "$x" "$y" 780
tap 'Rename app'
waitxy 'App name' >/dev/null
a shell input text 'Zebra%sReader'
tap 'Save name'
waitxy 'Zebra Reader' >/dev/null
a shell am force-stop "$pkg"
a shell pm disable-user --user 0 "$fixture"
launch
query 'Zebra%sReader'
waitxy 'Zebra Reader' >/dev/null
waitxy 'Disabled app' >/dev/null
echo 'PASS: rename persists through restart and freezing and is searchable.'
tap 'Hide keyboard'
tap 'Notification archive'
waitxy 'Back to EdgeSwitch panel' >/dev/null
a shell input keyevent KEYCODE_BACK
echo 'Android Back key sent to the archive.'
waitxy 'Zebra Reader' >/dev/null
panel
tap 'Notification archive'
tap 'Back to EdgeSwitch panel'
waitxy 'Zebra Reader' >/dev/null
# Exercise the real left-edge Back gesture with the keyboard hidden.
a shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural
sleep 1
tap 'Notification archive'
waitxy 'Back to EdgeSwitch panel' >/dev/null
screen=$(a shell wm size | tr -d '\r' | tail -1 | grep -oE '[0-9]+x[0-9]+')
w=${screen%x*}; h=${screen#*x}
a shell input swipe 0 "$((h/2))" "$((w/3))" "$((h/2))" 300
echo 'Android left-edge Back swipe sent to the archive.'
waitxy 'Zebra Reader' >/dev/null
panel
read -r x y <<<"$(waitxy 'Zebra Reader')"
a shell input swipe "$x" "$y" "$x" "$y" 780
tap 'Rename app'
tap 'Restore original name'
tap 'Clear search'
query 'Edge%sTest%sApp'
waitxy 'Edge Test App' >/dev/null
a shell pm enable --user 0 "$fixture"
echo 'PASS: saved rename survives restart and freezing, original and custom names search correctly, and Back restores the previous panel.'
