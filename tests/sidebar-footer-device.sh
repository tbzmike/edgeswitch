#!/usr/bin/env bash
# Run only on a disposable emulator. Clears the installed test app's data.
set -euo pipefail
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
pkg=za.co.edgeswitch.sidebar
a(){ timeout 65 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a shell input keyevent KEYCODE_WAKEUP || true
a shell svc power stayon true || true
a shell wm dismiss-keyguard || true
a install -r --no-incremental "${1:-build/EdgeSwitch-0.1.14.apk}"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell settings put secure show_ime_with_hard_keyboard 1
a shell ime enable com.android.inputmethod.latin/.LatinIME
a shell ime set com.android.inputmethod.latin/.LatinIME
a shell am start -W -n "$pkg/.MainActivity"
scratch=$(mktemp)
trap 'rm -f "$scratch"' EXIT
dump(){
 a shell uiautomator dump /sdcard/edgeswitch-footer.xml >/dev/null
 a exec-out cat /sdcard/edgeswitch-footer.xml > "$scratch"
}
xy(){
 python3 - "$scratch" "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter('node'):
    if sys.argv[2] in (n.get('text'),n.get('content-desc')):
        x,y,X,Y=map(int,re.findall(r'\d+',n.get('bounds')))
        if X>x and Y>y:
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
dump
tap 'Start sidebar'
sleep 2
p=$(window handle)
a shell input tap $p
sleep 2
dump
read -r kx ky <<<"$(xy 'Show keyboard')"
read -r cx cy <<<"$(xy 'Close EdgeSwitch panel')"
[[ $kx -lt $cx && $ky -eq $cy ]]
a shell input tap "$kx" "$ky"
ime true
a shell input text wifi
dump
xy 'Hide keyboard'
xy 'Close EdgeSwitch panel'
tap 'Hide keyboard'
ime false
dump
xy wifi
xy 'Show keyboard'
tap 'Close EdgeSwitch panel'
sleep 1
window handle
if window panel; then echo 'Panel did not close'; exit 1; fi
a shell input tap $p
sleep 2
dump
xy 'Close EdgeSwitch panel'
echo 'Sidebar footer passed: left keyboard toggles and retains query; right close hides the panel and leaves its handle working.'
