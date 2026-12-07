#!/usr/bin/env bash
# Run only on a disposable API 36 emulator. Clears EdgeSwitch data.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 32 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
dump() {
    a shell rm -f /sdcard/edgeswitch-tabs.xml
    a shell uiautomator dump /sdcard/edgeswitch-tabs.xml >/dev/null 2>&1 || return
    a exec-out cat /sdcard/edgeswitch-tabs.xml
}
mkdir -p diagnostics
trap 'dump > diagnostics/sidebar-tabs-ui.xml || true' ERR
source tests/sidebar-tab-navigation.sh
tab(){
    dump | python3 -c '
import re,sys,xml.etree.ElementTree as ET
root=ET.parse(sys.stdin)
for strip in root.iter("node"):
    if not strip.get("resource-id","").endswith(":id/sidebar_tab_strip"): continue
    assert strip.get("scrollable")=="true"
    l,t,r,b=map(int,re.findall(r"\d+",strip.get("bounds")))
    for n in strip.iter("node"):
        if n.get("text")==sys.argv[1]:
            x,y,X,Y=map(int,re.findall(r"\d+",n.get("bounds")))
            if l<=x<X<=r and t<=y<Y<=b and X-x >= (r-l)//4:
                if sys.argv[2]=="true": assert n.get("selected")=="true"
                print((x+X)//2,(y+Y)//2)
                sys.exit()
sys.exit(1)
' "$1" "${2:-false}"
}
a install -r --no-incremental "$1"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
for _ in {1..6}; do if tab 'All apps' true; then break; fi; sleep .5; done
tab 'Pinned'
tab 'Recent'
tab 'All apps' true
! tab 'Pairs' || { echo 'Last tab shown before scrolling'; exit 1; }
# The native scroll view should provide access to all 7 tabs without truncating labels.
scroll_sidebar_tabs forward
scroll_sidebar_tabs forward
pos=$(tab Pairs)
a shell input tap $pos
dump | grep -F 'Saved app pairs' >/dev/null
scroll_sidebar_tabs back
scroll_sidebar_tabs back
pos=$(tab Pinned)
a shell input tap $pos
tab Pinned true
echo 'PASS: Floating panel initially fits three tabs and horizontal swipes reach and activate Pairs, then Pinned.'
