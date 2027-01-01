#!/usr/bin/env bash
# Disposable Android emulator only. Installs both APKs and clears EdgeSwitch data.
set -euo pipefail
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 50 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a shell svc power stayon true
a shell wm dismiss-keyguard
a install -r --incremental "$1"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a install -r --incremental "$2"
a shell dumpsys package "$pkg" | grep 'versionCode=12' >/dev/null
a shell settings put secure show_ime_with_hard_keyboard 1
a shell ime enable com.android.inputmethod.latin/.LatinIME
a shell ime set com.android.inputmethod.latin/.LatinIME
a shell am start -W -n "$pkg/.MainActivity"
scratch=$(mktemp)
trap 'rm -f "$scratch"' EXIT
xy(){
 a shell uiautomator dump /sdcard/edgeswitch-keyboard.xml >/dev/null
 a exec-out cat /sdcard/edgeswitch-keyboard.xml > "$scratch"
 python3 - "$scratch" "$1" "${2:-}" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter('node'):
    if sys.argv[2] in (n.get('text'),n.get('content-desc')):
        if sys.argv[3] and n.get('checked') != sys.argv[3]:
            sys.exit(f'{sys.argv[2]} checked={n.get("checked")} expected {sys.argv[3]}')
        x,y,X,Y=map(int,re.findall(r'\d+',n.get('bounds')))
        if X>x and Y>y:
            print((x+X)//2,(y+Y)//2)
            break
else:
    sys.exit('Not visible: '+sys.argv[2])
PY
}
tap(){ local pt; pt=$(xy "$@"); a shell input tap $pt; }
handle(){
 local pos
 pos=$(a shell dumpsys window windows | python3 -c '
import re, sys
for window in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
    if "EdgeSwitch handle}" not in window.splitlines()[0]: continue
    m = re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",window)
    if m:
        x,y,X,Y = map(int,m.groups())
        print((x+X)//2,(y+Y)//2)
        break
else: sys.exit("No EdgeSwitch handle frame")')
 a shell input tap $pos
}
ime_state(){
 local state=$1
 for _ in $(seq 1 8); do
  if a shell dumpsys input_method | grep -F "mInputShown=$state" >/dev/null; then return 0; fi
  sleep 1
 done
 a shell dumpsys input_method | grep -E 'mInputShown=|mCurFocusedWindow=' || true
 return 1
}
sleep 2
xy 'Open keyboard on launch' false >/dev/null
tap 'Start EdgeSwitch'
sleep 2
ime_state false
handle
xy 'Search apps & settings' >/dev/null
ime_state false
tap 'Search apps & settings'
ime_state true
echo 'Off: opens without keyboard; manual search tap still shows it.'
tap 'Close'
ime_state false
tap 'Open keyboard on launch' false
xy 'Open keyboard on launch' true >/dev/null
a shell input keyevent KEYCODE_HOME
a shell am start -W -n "$pkg/.MainActivity"
xy 'Open keyboard on launch' true >/dev/null
ime_state false
handle
xy 'Search apps & settings' >/dev/null
ime_state true
a shell input text wifi
xy wifi >/dev/null
echo 'On: persists and automatically opens the keyboard with search ready to type.'
tap 'Close'
ime_state false
tap 'Open keyboard on launch' true
handle
xy 'Search apps & settings' >/dev/null
ime_state false
echo 'Off again: next sidebar opens without keyboard; signed upgrade installed in place.'
