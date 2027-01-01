#!/usr/bin/env bash
# Use only against a disposable Android emulator; native Pixel split is not asserted on AOSP.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 30 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){
    a shell rm -f /sdcard/edgeswitch-pairs-test.xml
    a shell uiautomator dump /sdcard/edgeswitch-pairs-test.xml >/dev/null 2>&1 || return
    a exec-out cat /sdcard/edgeswitch-pairs-test.xml
}
diagnostics(){
    dump > diagnostics/app-pairs-ui.xml || true
    a shell dumpsys window windows > diagnostics/app-pairs-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/app-pairs-logcat.txt || true
}
trap diagnostics ERR
xy(){
    dump | python3 -c '
import sys,re,xml.etree.ElementTree as ET
needle=sys.argv[1]
for node in ET.parse(sys.stdin).iter("node"):
    vals=(node.get("text",""),node.get("content-desc",""))
    if needle in vals or (needle.endswith("*") and any(s.startswith(needle[:-1]) for s in vals)):
        x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit(1)
' "$1" 2>/dev/null
}
wait_xy(){
    for _ in {1..12}; do if xy "$1"; then return; fi; sleep 1; done
    echo "Pairs test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(wait_xy "$1"); a shell input tap $p; }
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; }
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm enable --user 0 "$fixture"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
open_panel
if xy 'Hide keyboard' >/dev/null; then tap 'Hide keyboard'; fi
for _ in {1..8}; do
    if xy 'Pairs' >/dev/null 2>&1; then break; fi
    scroll_sidebar_tabs forward
    sleep .35
done
tap 'Pairs' 
tap 'Create app pair'
wait_xy 'Choose first app' >/dev/null
tap 'Back'
wait_xy 'Saved app pairs' >/dev/null
tap 'Create app pair'
tap 'Choose first app'
a shell input text 'Edge%sTest%sApp'
wait_xy 'Edge Test App' >/dev/null
a shell input keyevent KEYCODE_ENTER
tap 'Choose second app'
a shell input text 'com.android.settings'
wait_xy 'Settings' >/dev/null
a shell input keyevent KEYCODE_ENTER
wait_xy 'Saved app pairs' >/dev/null
wait_xy 'Open pair: *' >/dev/null
# A fresh service/process must read the saved pair, not just show a stale view.
a shell am force-stop "$pkg"
open_panel
if xy 'Hide keyboard' >/dev/null; then tap 'Hide keyboard'; fi
for _ in {1..8}; do
    if xy 'Pairs' >/dev/null 2>&1; then break; fi
    scroll_sidebar_tabs forward
    sleep .35
done
tap 'Pairs' 
wait_xy 'Open pair: *' >/dev/null
tap 'Remove pair: *'
wait_xy 'No saved app pairs yet.' >/dev/null
echo 'PASS: created an exact pair through the floating picker, reopened it after restart, and removed it in the Pairs tray.'
