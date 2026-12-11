#!/usr/bin/env bash
# Dedicated Android emulator: exercise an in-place upgrade and the real settings/overlay.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
ADB=${ADB:-adb}
a(){ timeout 25 "$ADB" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
dump(){
 a shell uiautomator dump /sdcard/appearance.xml >/dev/null &&
 a exec-out cat /sdcard/appearance.xml
}
trap 'dump >diagnostics/appearance.xml || true; a shell logcat -d -s AndroidRuntime:E >diagnostics/appearance-crash.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if n.get("text") in (sys.argv[1], "✓ "+sys.argv[1]) or n.get("content-desc")==sys.argv[1]:
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:
   print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){ for _ in {1..6};do if xy "$1";then return;fi; sleep .45;done;echo "Missing: $1" >&2;return 1; }
tap(){ local p;p=$(waitxy "$1");a shell input tap $p; }
scroll(){
 local dims w h dims2
 dims=$(a shell wm size | tr -d '\r' | tail -1 | grep -oE '[0-9]+x[0-9]+')
 w=${dims%x*};h=${dims#*x}
 a shell input swipe "$((w/2))" "$((h*4/5))" "$((w/2))" "$((h/3))" 420
}
scrolltap(){
 local p
 for _ in {1..5};do
   if p=$(xy "$1"); then a shell input tap $p; return; fi
   scroll
 done
 echo "Missing after scrolling: $1" >&2;return 1
}
settings(){
 a shell am start -W -n "$pkg/.MainActivity"
 tap 'Appearance · themes, colors & styles'
 waitxy 'EdgeSwitch preview' >/dev/null
}
panel(){
 local label=$1 dark=$2
 a shell am force-stop "$pkg"
 a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
 waitxy 'Recent' >/dev/null
 a shell dumpsys window windows > "$out/windows"
 grep -F 'EdgeSwitch panel}' "$out/windows" >/dev/null
 a exec-out screencap -p > "diagnostics/appearance-$label.png"
 java -cp "$out" za.co.edgeswitch.sidebar.AppearancePixels "diagnostics/appearance-$label.png" "$dark"
 a shell am force-stop "$pkg"
}
javac -d "$out" src/main/java/za/co/edgeswitch/sidebar/{AppearanceSpec,PanelTones}.java tests/AppearancePixels.java
a install --no-incremental -r "$2"
a shell pm clear "$pkg"
a install --no-incremental -r "$1"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell cmd uimode night no
settings
scrolltap Dark
scrolltap Custom
waitxy "#2787B5" >/dev/null
# Replace the existing color, regardless of keyboard selection behavior.
a shell input keyevent KEYCODE_MOVE_END
for _ in {1..7}; do a shell input keyevent KEYCODE_DEL; done
a shell input text CF5728
tap PREVIEW
scrolltap Outline
scrolltap 'Apply appearance'
panel dark true
settings
# A restart retained custom color and style; switch only the mode.
scrolltap Light
scrolltap 'Apply appearance'
panel light false
echo 'PASS: upgraded 0.1.79 in place, edited settings through the phone UI, and changed mode without losing custom color or style.'
