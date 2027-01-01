#!/usr/bin/env bash
# Tests real keyboard overlap for both another app's IME and EdgeSwitch search.
set -Eeuo pipefail
a() { timeout 30 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
log=diagnostics/keyboard-windows.txt
trap 'a shell dumpsys input_method > diagnostics/keyboard-ime.txt; a shell dumpsys window windows > diagnostics/keyboard-failure.txt; a exec-out screencap -p > diagnostics/keyboard-failure.png' ERR
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a logcat -c
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell settings put secure show_ime_with_hard_keyboard 1
a shell am start -W -n "$pkg/.MainActivity"
source "$(dirname "$0")/finish-whats-new-guide.sh"
finish_whats_new_guide a
center() {
  a shell uiautomator dump /sdcard/edgeswitch-ime.xml >/dev/null
  a exec-out cat /sdcard/edgeswitch-ime.xml > /tmp/edgeswitch-ime.xml
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as E
for n in E.parse('/tmp/edgeswitch-ime.xml').iter('node'):
    if sys.argv[1] in (n.get('text'),n.get('content-desc')):
        x,y,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit('Not on screen: '+sys.argv[1])
PY
}
tap() { local xy; xy=$(center "$1"); a shell input tap $xy; }
windows() { a shell dumpsys window windows > "$log"; }
frame() {
  python3 - "$log" "$1" <<'PY'
import re,sys
for s in re.split(r"\n\s*Window #\d+",open(sys.argv[1]).read()):
    if sys.argv[2]+'}' not in s.splitlines()[0]: continue
    m=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",s)
    if m:
        l,t,r,b=map(int,m.groups())
        if sys.argv[2]=='InputMethod':
            # Gboard's window may fill the display with a transparent upper area;
            # the content inset, not that transparent edge, marks the keyboard top.
            content=re.search(r"mGivenContentInsets=\[-?\d+,(-?\d+)\]",s)
            if content: t+=int(content.group(1))
        print(l,t,r,b); break
else: sys.exit('Window frame unavailable: '+sys.argv[2])
PY
}
ime() {
  local expected=$1 state
  for _ in {1..16}; do
    state=$(a shell dumpsys input_method)
    if grep -q "mInputShown=$expected" <<<"$state"; then sleep 1; return; fi
    sleep .35
  done
  echo "Keyboard visibility never became $expected" >&2; return 1
}
refresh_count() {
  a logcat -d -s EdgeSwitch:D | awk '/Search data refreshed for keyboard/{n++} END {print n+0}'
}
refreshed() {
  local expected=$1
  for _ in {1..25}; do
    [[ $(refresh_count) == "$expected" ]] && return 0
    sleep .4
  done
  echo "Expected $expected keyboard refreshes, got $(refresh_count)" >&2
  return 1
}
above() {
  local item=$1; local left top right bottom il it ir ib
  read -r left top right bottom <<<"$(frame "$item")"
  read -r il it ir ib <<<"$(frame InputMethod)"
  for _ in {1..10}; do
    if [[ $bottom -le $it && $bottom -gt $top && $ib -gt $it ]]; then
      echo "$item: $left $top $right $bottom; keyboard: $il $it $ir $ib"
      return 0
    fi
    sleep .4; windows
    read -r left top right bottom <<<"$(frame "$item")"
    read -r il it ir ib <<<"$(frame InputMethod)"
  done
  echo "$item overlaps keyboard: $left $top $right $bottom; keyboard: $il $it $ir $ib" >&2
  return 1
}
restored() {
  local target=$1 expected=$2
  for _ in {1..10}; do
    windows
    [[ $(frame "$target") != "$expected" ]] || return 0
    sleep .4
  done
  echo "$target did not return to $expected" >&2
  return 1
}
tap 'Start EdgeSwitch'
sleep 1; windows
read -r l t r b <<<"$(frame 'EdgeSwitch handle')"
height=$(a shell wm size | tr -d '\r' | tail -1 | sed 's/.*x//')
x=$(((l+r)/2)); y=$(((t+b)/2))
a shell input draganddrop "$x" "$y" "$x" "$((height-84))" 650
sleep 1; windows
low=$(frame 'EdgeSwitch handle')
read -r l t r b <<<"$low"
[[ $t -gt $((height*3/4)) ]]
a shell am start -W -n "$fixture/.FixtureActivity" --ez keyboard_fixture true
tap 'Window keyboard test'
ime true; windows
above 'EdgeSwitch handle'
[[ $(refresh_count) == 0 ]]
a shell input keyevent KEYCODE_BACK
ime false
restored 'EdgeSwitch handle' "$low"
a shell input tap "$(((l+r)/2))" "$(((t+b)/2))"
sleep 1; windows
original_panel=$(frame 'EdgeSwitch panel')
[[ $(refresh_count) == 0 ]]
tap 'Show keyboard'
ime true; windows
above 'EdgeSwitch handle'
above 'EdgeSwitch panel'
a shell input text 'keyboard'
refreshed 1
center 'keyboard' >/dev/null
tap 'Hide keyboard'
ime false
restored 'EdgeSwitch handle' "$low"
restored 'EdgeSwitch panel' "$original_panel"
tap 'Show keyboard'
ime true
sleep 1
[[ $(refresh_count) == 1 ]]
tap 'Hide keyboard'
ime false
echo 'PASS: external IME, sidebar IME, typing, visible footer and handle-restoration.'
a shell input keyevent KEYCODE_HOME
a shell cmd window user-rotation lock 1
sleep 2
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
ime true; windows
above 'EdgeSwitch panel'
above 'EdgeSwitch handle'
refreshed 1
a shell input keyevent KEYCODE_HOME
a shell cmd window user-rotation free
echo 'PASS: EdgeSwitch search and handle geometry after landscape rotation.'
