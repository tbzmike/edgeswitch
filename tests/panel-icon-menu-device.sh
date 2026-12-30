#!/usr/bin/env bash
# Run only on a disposable emulator. Clears the installed test app's data.
set -Eeuo pipefail
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
pkg=za.co.edgeswitch.sidebar
a(){ timeout 65 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a shell input keyevent KEYCODE_WAKEUP || true
a shell svc power stayon true || true
a shell wm dismiss-keyguard || true
a shell wm size 1080x2400
a install -r --no-incremental "${1:-build/emulator-app.apk}"
a install -r --no-incremental "${2:-build/emulator-fixture.apk}"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell settings put secure show_ime_with_hard_keyboard 1
keyboard_ime=$(a shell settings get secure default_input_method | tr -d '\r')
if [[ -z "$keyboard_ime" || "$keyboard_ime" == null ]]; then
 keyboard_ime=$(a shell ime list -s | tr -d '\r' | awk 'NR==1 { print; exit }')
fi
[[ -n "$keyboard_ime" && "$keyboard_ime" != null ]]
a shell ime enable "$keyboard_ime"
a shell ime set "$keyboard_ime"
a shell am start -W -n "$pkg/.MainActivity"
scratch=$(mktemp)
trap 'rm -f "$scratch"' EXIT
dump(){
 a shell uiautomator dump /sdcard/edgeswitch-footer.xml >/dev/null
 a exec-out cat /sdcard/edgeswitch-footer.xml > "$scratch"
}
xy(){
 python3 - "$scratch" "$@" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter('node'):
    if sys.argv[2] in (n.get('text'),n.get('content-desc')):
        x,y,X,Y=map(int,re.findall(r'\d+',n.get('bounds')))
        if X>x and Y>y:
            if len(sys.argv)>3:
                print(X-x,Y-y)
            else:
                print((x+X)//2,(y+Y)//2)
            break
else:
    sys.exit('Not visible: '+sys.argv[2])
PY
}
tap(){ local p;for _ in {1..10};do dump;if p=$(xy "$1" 2>/dev/null);then a shell input tap $p;return;fi;sleep .4;done;echo "Not visible: $1";return 1; }
window(){
 a shell dumpsys window windows | python3 -c '
import re,sys
kind=sys.argv[1]
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
    if "EdgeSwitch "+kind+"}" not in w.splitlines()[0]: continue
    m=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",w)
    if m:
        x,y,X,Y=map(int,m.groups()); print((x+X)//2,(y+Y)//2); break
else: sys.exit(1)' "$1"
}
ime(){
 for i in $(seq 1 5); do
  if a shell dumpsys input_method | grep -F "mInputShown=$1" >/dev/null; then return 0; fi
  sleep 1
 done
 return 1
}
mkdir -p diagnostics
trap 'echo "Failed at line $LINENO: $BASH_COMMAND" >&2; cp "$scratch" diagnostics/sidebar-footer.xml; a shell dumpsys window windows > diagnostics/sidebar-windows.txt; a shell logcat -d -s AndroidRuntime:E > diagnostics/sidebar-crash.txt' ERR
dump
if xy 'Set up EdgeSwitch' >/dev/null; then
 for _ in {1..4}; do
  if xy 'Continue to EdgeSwitch' >/dev/null; then break; fi
  a shell input swipe 500 1600 500 700 350
  dump
 done
 tap 'Continue to EdgeSwitch'
 dump
fi
for _ in {1..12};do
 dump
 if xy 'Start EdgeSwitch' >/dev/null 2>&1||xy 'Sidebar is on' >/dev/null 2>&1;then break;fi
 for label in 'Continue without sidebar' 'Skip setup for now' 'Done' 'Skip all tutorials';do
  if pos=$(xy "$label" 2>/dev/null);then a shell input tap $pos;break;fi
 done
 sleep .3
done
dump
if xy 'Start EdgeSwitch' >/dev/null 2>&1;then tap 'Start EdgeSwitch';fi
sleep 2
p=$(window handle)
a shell input tap $p
sleep 2
dump

density=$(a shell wm density | tr -d '\r' | awk '/Override density/{o=$NF}/Physical density/{p=$NF}END{print o?o:p}')
[[ "$density" =~ ^[0-9]+$ ]]
for mode in Full Compact Simple;do
 if [[ "$mode" == Full ]];then next='Compact mode';base=34
 elif [[ "$mode" == Compact ]];then next='Simple mode';base=34
 else next='Full mode';base=50;fi
 tap 'Open EdgeSwitch settings'
 for step in 0 2 5;do
  dump
  if xy 'Clear settings search' >/dev/null 2>&1;then tap 'Clear settings search';fi
  tap 'Search EdgeSwitch settings'
  a shell input text icon%ssize
  tap 'App icon size'
  case "$step" in 0) scale='1×';;2) scale='1.8×';;5) scale='3×';;esac
  tap "$scale"
  sleep .5
  p=$(window handle)
  a shell input tap $p
  tap 'Show keyboard'
  a shell input text Edge%sTest%sApp
  tap 'Hide keyboard'
  for _ in {1..10};do
   dump
   if read -r width height < <(xy 'App icon: Edge Test App' size 2>/dev/null);then break;fi
   sleep .4
  done
  expected=$(python3 - "$density" "$base" "$step" <<'PY_EXPECT'
import math,sys
d,b,s=map(int,sys.argv[1:])
print(math.floor(math.floor(b*d/160+.5)*(1+s*.4)+.5))
PY_EXPECT
)
  echo "ICON_MENU mode=$mode step=$step expected=$expected actual=$width x $height"
  [[ "$width" -eq "$expected" && "$height" -eq "$expected" ]]
  cp "$scratch" "diagnostics/panel-icon-menu-$mode-$step.xml"
  if [[ "$step" != 5 ]];then tap 'Open EdgeSwitch settings';fi
 done
 dump
 xy "$next" >/dev/null
 if [[ "$mode" != Simple ]];then tap "$next";fi
done
echo 'PASS actual native Settings icon-size menu changed visible icon pixel bounds at all 3 scales in every mode.'
