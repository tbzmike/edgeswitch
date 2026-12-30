#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
adb install -r --no-incremental build/emulator-app.apk
adb shell pm clear "$pkg"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am start -W -n "$pkg/.MainActivity"
mkdir -p diagnostics
dump(){ adb shell uiautomator dump /sdcard/es-diag.xml >/dev/null; adb exec-out cat /sdcard/es-diag.xml; }
point(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if n.get("package")=="za.co.edgeswitch.sidebar" and sys.argv[1] in (n.get("text"),n.get("hint"),n.get("content-desc")):
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>x and b>y:print((x+r)//2,(y+b)//2);break
else:sys.exit(1)
' "$1"; }
trap 'dump > diagnostics/freezer-refinement.xml || true; adb logcat -d > diagnostics/freezer-refinement-log.txt || true' ERR
pt=
# A fresh install first exposes the welcome screen; skip optional setup.
for i in $(seq 1 12); do
 if pt=$(point "Skip setup for now"); then adb shell input tap $pt; break; fi
 sleep 1
done
for i in $(seq 1 12); do
 if pt=$(point "CONTINUE WITHOUT SIDEBAR"); then adb shell input tap $pt; break; fi
 sleep 1
done
pt=
# Open Freezer the same way a user does; never start its private component.
for i in $(seq 1 20); do
 if pt=$(point "Search EdgeSwitch settings"); then break; fi
 sleep 1
done
test -n "$pt"
adb shell input tap $pt
adb shell input text 'Auto%sFreeze'
sleep 1
dump > diagnostics/freezer-settings-search.xml
# The IME Search action activates the exact top Settings match. Never swipe
# until the actual Settings destination has become foreground.
adb shell input keyevent KEYCODE_ENTER
for i in $(seq 1 15); do
 if adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$pkg/.AutoFreezeActivity"; then break; fi
 sleep 1
done
adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$pkg/.AutoFreezeActivity"
sleep 1
pt=
for i in $(seq 1 12); do
 if pt=$(point "Auto Freeze diagnostics"); then break; fi
 size=$(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+')
 width=${size%x*}; height=${size#*x}
 adb shell input swipe "$((width/2))" "$((height*4/5))" "$((width/2))" "$((height/5))" 350
 sleep 1
done
test -n "$pt"
adb shell input tap $pt
for i in $(seq 1 15); do
 if dump > diagnostics/freezer-refinement.xml && grep -F "No apps were frozen, enabled or force-stopped." diagnostics/freezer-refinement.xml; then
  grep -F "No recorded Auto Freeze decisions yet." diagnostics/freezer-refinement.xml
  echo "PASS: opened read-only diagnostics on actual Auto Freeze screen."
  exit 0
 fi
 sleep 1
done
exit 1
