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
tap 'Open EdgeSwitch settings'
dump
if xy 'Clear settings search' >/dev/null 2>&1;then tap 'Clear settings search';fi
tap 'Search EdgeSwitch settings'
a shell input text icon%ssize
tap 'App icon size'
tap '3×'
sleep .5
p=$(window handle)
a shell input tap $p
for mode in Full Compact Simple;do
 if [[ "$mode" == Full ]];then next='Compact mode';base=34
 elif [[ "$mode" == Compact ]];then next='Simple mode';base=34
 else next='Full mode';base=50;fi
 expected=$(python3 - "$density" "$base" <<'PY_EXPECT'
import math,sys
d,b=map(int,sys.argv[1:]);print(3*math.floor(b*d/160+.5))
PY_EXPECT
)
 match=''
 for _ in {1..12};do
  dump
  if match=$(python3 - "$scratch" "$expected" <<'PY_BOUNDS'
import re,sys,xml.etree.ElementTree as E
expected=int(sys.argv[2])
for n in E.parse(sys.argv[1]).iter('node'):
 title=n.get('content-desc','')
 if not title.startswith('App icon: '):continue
 l,t,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
 if r-l==expected and b-t==expected:
  print(title);break
else:sys.exit(1)
PY_BOUNDS
  );then break;fi
  sleep .5
 done
 [[ -n "$match" ]]
 echo "ICON_MENU_MODE mode=$mode step=5 expected=$expected actual=$expected x $expected ($match)"
 cp "$scratch" "diagnostics/panel-icon-menu-$mode-5.xml"
 if [[ "$mode" == Full ]];then
  # Launch an actual app through the panel to supply a recent for Compact.
  tap "$match";sleep 1
  p=$(window handle);a shell input tap $p
 fi
 tap "$next"
done
echo 'PASS actual native Settings 3× selection retained visible exact icon bounds after switching Full, Compact and Simple.'
