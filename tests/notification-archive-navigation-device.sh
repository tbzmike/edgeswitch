#!/bin/bash
# Run only on a disposable Android emulator. Clears this test app's data.
set -euo pipefail
[[ $# == 1 ]] || { echo "Usage: $0 signed-apk" >&2; exit 2; }
apk=$1
adb=${ADB:-adb}; target=${EV:-emulator-5554}
pkg=za.co.edgeswitch.sidebar
a(){ timeout 45 "$adb" -s "$target" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
scratch=$(mktemp)
trap 'rm -f "$scratch"' EXIT
a install -r --no-incremental "$apk"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -n "$pkg/.MainActivity"
dump(){
    a shell uiautomator dump /sdcard/edgeswitch-archive-back.xml >/dev/null
    a exec-out cat /sdcard/edgeswitch-archive-back.xml > "$scratch"
}
tap(){
    dump
    local xy
    xy=$(python3 - "$scratch" "$1" <<'PY'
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
)
    a shell input tap $xy
}
window(){
    a shell dumpsys window windows | python3 -c '
import re,sys
name=sys.argv[1]
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
    if "EdgeSwitch "+name+"}" not in w.splitlines()[0]:continue
    m=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",w)
    if m:
        x,y,X,Y=map(int,m.groups())
        print((x+X)//2,(y+Y)//2)
        break
else:
    sys.exit(1)' "$1"
}
archive(){ a shell dumpsys activity activities | grep -E '(topResumedActivity|mResumedActivity).*NotificationArchiveActivity' >/dev/null; }
settings(){ a shell dumpsys activity activities | grep -E '(topResumedActivity|mResumedActivity).*MainActivity' >/dev/null; }
wait_for(){
    for _ in $(seq 1 15);do if "$@";then return 0;fi;sleep .5;done
    return 1
}
# Settings entry without a running handle; Back opens a temporary panel.
size=$(a shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tail -1)
width=${size%x*}; height=${size#*x}
for _ in $(seq 1 8); do
    if tap 'Notification archive (root test)' 2>/dev/null; then break; fi
    a shell input swipe "$((width/2))" "$((height*4/5))" "$((width/2))" "$((height/4))" 300
done
wait_for archive
a shell input keyevent KEYCODE_BACK
wait_for window panel
! settings
! window handle
tap 'Close EdgeSwitch panel'
! window panel
# Handle entry with an enabled sidebar; Back reuses that service.
a shell am start -W -n "$pkg/.MainActivity"
tap 'Start sidebar'
wait_for window handle
a shell input keyevent KEYCODE_HOME
a shell input tap $(window handle)
wait_for window panel
tap 'Notification archive'
wait_for archive
if [[ $(a shell settings get secure navigation_mode | tr -d '\r') == 2 ]]; then
    a shell input swipe 1 "$((height/2))" "$((width/3))" "$((height/2))" 220
else
    a shell input keyevent KEYCODE_BACK
fi
wait_for window panel
! settings
window handle
echo 'Archive Back on Android: Settings and panel entry both return to an overlay, preserving the handle state.'
