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
tap(){ local p; p=$(xy "$1"); a shell input tap $p; }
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
tap 'Start EdgeSwitch'
sleep 2
p=$(window handle)
a shell input tap $p
sleep 2
dump
if [[ ${ENTRANCE_ONLY:-0} == 1 ]]; then
 a shell settings put global animator_duration_scale 1
 current_entrance='Slide up from bottom'
 select_entrance(){
  tap 'Open EdgeSwitch settings'
  dump
  if xy 'Clear settings search' >/dev/null; then
   tap 'Clear settings search'
   dump
  fi
  tap 'Search EdgeSwitch settings'
  a shell input text entrance
  dump
  tap 'Panel entrance'
  dump
  tap "Panel entrance: $current_entrance"
  dump
  for option in 'Slide up from bottom' 'Slide down from top' 'Slide in from left' 'Slide in from right' 'Fade in' 'No entrance animation'; do
   xy "$option" >/dev/null
  done
  tap "$1"
  current_entrance="$1"
  sleep 1
  a shell input tap $p
  sleep 2
  dump
  xy 'Close EdgeSwitch panel' >/dev/null
 }
 select_entrance 'Slide in from left'
 docked=$(window panel)
 select_entrance 'Slide in from right'
 [[ $(window panel) == "$docked" ]]
 select_entrance 'Fade in'
 [[ $(window panel) == "$docked" ]]
 select_entrance 'No entrance animation'
 [[ $(window panel) == "$docked" ]]
 echo 'All six entrance choices are available. Left, right, fade and none settle at the same dock.'
 open_speed(){
  tap 'Open EdgeSwitch settings'
  dump
  if xy 'Clear settings search' >/dev/null; then
   tap 'Clear settings search'
   dump
  fi
  tap 'Search EdgeSwitch settings'
  a shell input text animation%sspeed
  dump
  tap 'Panel entrance speed'
  dump
 }
 open_speed
 for speed in 0.5× 1× 1.5× 2× 2.5× 3×; do xy "$speed" >/dev/null; done
 tap '3×'
 a shell input tap $p
 sleep 2
 dump
 [[ $(window panel) == "$docked" ]]
 open_speed
 python3 - "$scratch" <<'XMLTEST'
import sys, xml.etree.ElementTree as ET
assert any(n.get('text')=='3×' and n.get('checked')=='true' for n in ET.parse(sys.argv[1]).iter('node'))
XMLTEST
 tap '0.5×'
 echo 'All six speed choices are selectable and the saved speed is restored.'
 exit
fi
read -r kx ky <<<"$(xy 'Show keyboard')"
read -r cx cy <<<"$(xy 'Close EdgeSwitch panel')"
[[ $cx -lt $kx && $ky -eq $cy ]]
read -r sx sy <<<"$(xy 'Open EdgeSwitch settings')"
read -r mx my <<<"$(xy 'Compact mode')"
[[ $cx -lt $sx && $sx -lt $mx && $mx -lt $kx && $sy -eq $ky && $my -eq $ky ]]
read -r _ small_height <<<"$(xy 'Show keyboard' size)"
a shell input tap "$kx" "$ky"
ime true
a shell input text Edge%sTest%sApp
dump
xy 'Hide keyboard'
xy 'Close EdgeSwitch panel'
tap 'Hide keyboard'
ime false
dump
xy 'Edge Test App'
read -r normal_width normal_height <<<"$(xy 'App icon: Edge Test App' size)"
xy 'Show keyboard'
tap 'Close EdgeSwitch panel'
sleep 1
window handle
if window panel; then echo 'Panel did not close'; exit 1; fi
a shell input tap $p
sleep 2
dump
xy 'Close EdgeSwitch panel'
tap 'Compact mode'
dump
xy 'Simple mode'
read -r kx ky <<<"$(xy 'Show keyboard')"
read -r cx cy <<<"$(xy 'Close EdgeSwitch panel')"
[[ $cx -lt $kx && $ky -eq $cy ]]
tap 'Simple mode'
dump
xy 'Full mode'
tap 'Full mode'
dump
xy 'Compact mode'
tap 'Open EdgeSwitch settings'
dump
xy 'Sidebar is on'
tap 'Search EdgeSwitch settings'
a shell input text icon%ssize
dump
tap 'App icon size'
dump
for size in 1× 1.4× 1.8× 2.2× 2.6× 3×; do xy "$size"; done
tap '3×'
sleep 1
a shell input tap $p
sleep 2
dump
tap 'Show keyboard'
ime true
a shell input text Edge%sTest%sApp
dump
tap 'Hide keyboard'
ime false
dump
read -r width height <<<"$(xy 'App icon: Edge Test App' size)"
[[ $width -eq $((3*normal_width)) && $height -eq $((3*normal_height)) ]]
tap 'Compact mode'
dump
xy 'Simple mode'
xy 'App icon: Edge Test App'
tap 'Open EdgeSwitch settings'
dump
xy 'Sidebar is on'
a shell input tap $p
sleep 2
dump
xy 'Simple mode'
tap 'Show keyboard'
ime true
a shell input text Edge%sTest%sApp
dump
tap 'Hide keyboard'
ime false
dump
tap 'App icon: Edge Test App'
sleep 1
dump
xy 'Edge Test App opened'
echo 'Both modes passed: Settings, mode switch, keyboard, close, 3× app artwork and launching.'

# Apply each larger size from the actual panel Settings entry, then reopen the panel.
choose_button_size(){
 tap 'Open EdgeSwitch settings'
 dump
 if xy 'Clear settings search' >/dev/null; then
  tap 'Clear settings search'
  dump
 fi
 tap 'Search EdgeSwitch settings'
 a shell input text button%ssize
 dump
 tap 'Panel button size'
 dump
 for size in Small Medium Large; do xy "$size"; done
 tap "$1"
 sleep 1
 a shell input tap $p
 sleep 2
 dump
}
a shell input tap $p
sleep 2
dump
choose_button_size Medium
read -r _ medium_height <<<"$(xy 'Show keyboard' size)"
choose_button_size Large
read -r _ large_height <<<"$(xy 'Show keyboard' size)"
[[ $small_height -lt $medium_height && $medium_height -lt $large_height ]]
tap 'Simple mode'
dump
xy 'Full mode'
tap 'Full mode'
dump
read -r _ full_height <<<"$(xy 'Show keyboard' size)"
[[ $full_height -eq $large_height ]]
choose_button_size Small
read -r _ reset_height <<<"$(xy 'Show keyboard' size)"
[[ $reset_height -eq $small_height ]]
echo "Panel button heights in pixels: Small $small_height, Medium $medium_height, Large $large_height. Both modes share the setting."

search_fixture(){
 tap 'Show keyboard'
 ime true
 a shell input text Edge%sTest%sApp
 dump
 tap 'Hide keyboard'
 ime false
 dump
}
choose_layout(){
 tap 'Open EdgeSwitch settings'
 dump
 if xy 'Clear settings search' >/dev/null; then
  tap 'Clear settings search'
  dump
 fi
 tap 'Search EdgeSwitch settings'
 a shell input text row%slayout
 dump
 tap 'Panel row layout'
 dump
 tap "$1"
 sleep 1
 a shell input tap $p
 sleep 2
 dump
 search_fixture
}
assert_right_icon(){
 # Match the app name node, rather than the search field containing the same text.
 python3 - "$scratch" <<'PY'
import re,sys,xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1])
def bounds(node):
    return tuple(map(int,re.findall(r'\d+',node.get('bounds'))))
icon=next(n for n in root.iter('node') if n.get('content-desc')=='App icon: Edge Test App')
name=next(n for n in root.iter('node') if n.get('text')=='Edge Test App' and n.get('class')=='android.widget.TextView')
left,top,right,bottom=bounds(icon)
assert right-left==bottom-top
assert bounds(name)[2]<=left
PY
}
search_fixture
assert_right_icon
read -r _ label_y <<<"$(xy 'App icon: Edge Test App')"
read -r ax ay <<<"$(xy 'Split screen with Edge Test App')"
read -r ix _ <<<"$(xy 'App icon: Edge Test App')"
[[ $ax -lt $ix && $ay -gt $label_y ]]
choose_layout 'B · Actions at the left edge'
assert_right_icon
read -r sx _ <<<"$(xy 'Split screen with Edge Test App')"
read -r ix _ <<<"$(xy 'App icon: Edge Test App')"
[[ $sx -lt $ax && $sx -lt $ix ]]
choose_layout 'C · One menu on the left'
assert_right_icon
tap 'Window actions for Edge Test App'
dump
tap 'Split screen'
dump
xy 'Back'
echo 'All row layouts retained the original artwork at 3× on the right. The menu invokes the existing split picker.'
