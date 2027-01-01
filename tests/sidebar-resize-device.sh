#!/usr/bin/env bash
# A regular handle tap and real screen-coordinate swipes against a disposable emulator.
set -euo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}; pkg=za.co.edgeswitch.sidebar
a(){ timeout 30 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
sh(){ a shell "$@"; }
a install -r --no-incremental "${1:-build/emulator-app.apk}"
sh pm clear "$pkg"
sh appops set "$pkg" SYSTEM_ALERT_WINDOW allow
sh input keyevent KEYCODE_WAKEUP || true
sh svc power stayon true || true
sh wm dismiss-keyguard || true
sh am start -W -n "$pkg/.MainActivity"
source "$(dirname "$0")/finish-whats-new-guide.sh"
finish_whats_new_guide a
scratch=$(mktemp)
trap 'rm -f "$scratch"' EXIT
tap_label(){
    sh rm -f /sdcard/edgeswitch-resize.xml
    sh uiautomator dump /sdcard/edgeswitch-resize.xml >/dev/null
    a exec-out cat /sdcard/edgeswitch-resize.xml > "$scratch"
    local point
    point=$(python3 - "$scratch" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter("node"):
    if sys.argv[2] in (node.get("text"),node.get("content-desc")):
        x,y,r,b=map(int,re.findall(r"-?\d+",node.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit("Control not visible: "+sys.argv[2])
PY
)
    sh input tap $point
}
frame(){
    sh dumpsys window windows | python3 -c '
import re,sys
for window in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
    if "EdgeSwitch "+sys.argv[1]+"}" not in window.splitlines()[0]: continue
    m=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",window)
    if m:
        print(*m.groups())
        break
else: sys.exit("EdgeSwitch "+sys.argv[1]+" was not found")' "$1"
}
tap_label 'Start EdgeSwitch'
sleep 1
handle=$(frame handle)
read -r l t r b <<<"$handle"
open_panel(){
    sh input tap "$(((l+r)/2))" "$(((t+b)/2))"
    sleep 1
}
open_panel
dpi=$(sh wm density | tr -d '\r' | awk '/density:/{d=$NF}END{print d}')
[[ $dpi =~ ^[0-9]+$ ]]
rim=$(( (5*dpi+80)/160 ))
distance=$(( (28*dpi+80)/160 ))
expected(){
    python3 - "$@" <<'PY'
import sys
edge=sys.argv[1]
before=list(map(int,sys.argv[2].split()))
after=list(map(int,sys.argv[3].split()))
delta=[a-b for a,b in zip(after,before)]
signs={"left":[1,0,0,0],"top":[0,1,0,0],"right":[0,0,-1,0],"bottom":[0,0,0,-1],
       "top-left":[1,1,0,0],"top-right":[0,1,-1,0],
       "bottom-left":[1,0,0,-1],"bottom-right":[0,0,-1,-1]}[edge]
if len(delta)!=4 or any(abs(a)>2 if not sign else a*sign<6 for a,sign in zip(delta,signs)):
    sys.exit(f"{edge} incorrect: {before} -> {after}, delta {delta}")
print(f"{edge} resized correctly: {before} -> {after}")
PY
}
drag_edge(){
    local edge="$1" before="$2" direction="$3" a1 b1 a2 b2 x y dx=0 dy=0
    read -r a1 b1 a2 b2 <<<"$before"
    x=$(( (a1+a2)/2 )); y=$(( (b1+b2)/2 ))
    case "$edge" in *left) x=$((a1+rim)); dx=$((distance*direction));; *right) x=$((a2-rim)); dx=$((-distance*direction));; esac
    case "$edge" in top*) y=$((b1+rim)); dy=$((distance*direction));; bottom*) y=$((b2-rim)); dy=$((-distance*direction));; esac
    sh input swipe "$x" "$y" "$((x+dx))" "$((y+dy))" 500
    sleep .35
}
for edge in left right top bottom top-left top-right bottom-left bottom-right; do
    before=$(frame panel)
    drag_edge "$edge" "$before" 1
    after=$(frame panel)
    expected "$edge" "$before" "$after"
    # Reset dimensions so one edge's minimum-size limit cannot skew the next.
    if [[ $edge != bottom-right ]]; then drag_edge "$edge" "$after" -1; fi
done
after=$(frame panel)
tap_label 'Close EdgeSwitch panel'
[[ $(frame handle) == "$handle" ]] # never resizes or moves the launcher handle
if frame panel >/dev/null 2>&1; then echo 'Footer no longer closes panel'; exit 1; fi
open_panel
reopened=$(frame panel)
python3 - "$after" "$reopened" "$dpi" <<'PY'
import sys
before,reopened=[list(map(int,s.split())) for s in sys.argv[1:3]]
tolerance=max(2,int(sys.argv[3])//160+1)
assert all(abs(x-y)<=tolerance for x,y in zip(before,reopened)), (before,reopened)
print("Panel resize persisted after close/reopen; handle unchanged.")
PY
