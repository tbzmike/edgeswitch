#!/usr/bin/env bash
# Disposable Android emulator, no root or Usage Access required.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edge-recent-time.xml >/dev/null && a exec-out cat /sdcard/edge-recent-time.xml; }
trap 'dump > diagnostics/recent-time-ui.xml || true; a shell dumpsys window windows > diagnostics/recent-time-windows.txt || true; a shell logcat -d -s AndroidRuntime:E > diagnostics/recent-time-crash.txt || true' ERR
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
wait_row(){
 for _ in {1..10}; do
   if dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
root=E.parse(sys.stdin)
parents={child: parent for parent in root.iter("node") for child in parent}
for control in root.iter("node"):
 if control.get("content-desc")!="Split screen with Edge Test App": continue
 row=control
 while row in parents:
  row=parents[row]
  if any(n.get("content-desc")=="App icon: Edge Test App" for n in row.iter("node")):
   break
 for label in row.iter("node"):
  spoken=label.get("content-desc","")
  if re.fullmatch(r"Last launched (Just now|[1-9][0-9]? min ago)",spoken):
   assert label.get("text") in spoken
   print(spoken);sys.exit(0)
sys.exit(1)
'; then return; fi
   sleep .5
 done
 echo 'No launch timestamp in fixture Recent row' >&2
 return 1
}
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell pm enable --user 0 "$fixture"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
launch
tap 'Search apps & settings'
a shell input text 'Edge%sTest%sApp'
tap 'Hide keyboard'
tap 'Edge Test App'
for _ in {1..10}; do
 a shell dumpsys activity activities | grep 'topResumedActivity.*za.co.edgeswitch.testfixture.*FixtureActivity' >/dev/null && break
 sleep .5
done
a shell dumpsys activity activities | grep 'topResumedActivity.*za.co.edgeswitch.testfixture.*FixtureActivity' >/dev/null
launch
tap 'Recent'
wait_row
tap 'Close EdgeSwitch panel'
a shell am force-stop "$pkg"
launch
tap 'Recent'
wait_row
tap 'All apps'
if dump | grep -q 'Last launched'; then echo 'Recent timestamp leaked into All apps' >&2; exit 1; fi
echo 'PASS: real launch writes the timestamp, restarts preserve it, and only Recent shows it.'
