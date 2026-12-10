#!/usr/bin/env bash
# Use only on a disposable emulator.
set -euo pipefail
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 30 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm enable --user 0 "$fixture"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
trap 'dump > diagnostics/search-tags-ui.xml 2>/dev/null || true; a exec-out screencap -p > diagnostics/search-tags-ui.png || true' ERR
mkdir -p diagnostics
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; }
dump(){
  a shell rm -f /sdcard/edgeswitch-tags.xml
  a shell uiautomator dump /sdcard/edgeswitch-tags.xml >/dev/null || return 1
  a exec-out cat /sdcard/edgeswitch-tags.xml
}
xy(){
  dump | python3 -c '
import sys,re,xml.etree.ElementTree as E
term=sys.argv[1]
for n in E.parse(sys.stdin).iter("node"):
    if term in (n.get("text"),n.get("content-desc")):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else:
    sys.exit(1)
' "$1"
}
wait_xy(){
  for _ in {1..12}; do if xy "$1"; then return; fi; sleep 1; done
  echo "Missing UI element: $1" >&2; return 1
}
tap(){ local p; p=$(wait_xy "$1"); a shell input tap $p; }
open_panel
tap 'Search apps & settings'
a shell input text 'Edge%sTest%sApp'
tap 'Tags for Edge Test App'
tap 'Add tag'
tap 'Tag name'
a shell input text 'tagzebrafixture'
tap 'Save tag'
wait_xy 'Tags: tagzebrafixture' >/dev/null
wait_xy 'Close EdgeSwitch panel' >/dev/null
tap 'Close EdgeSwitch panel'
# Reopen from a fresh app process to confirm this was saved rather than just painted.
a shell am force-stop "$pkg"
open_panel
tap 'Search apps & settings'
a shell input text 'tag%stagzebrafixture'
wait_xy 'Edge Test App' >/dev/null
wait_xy 'Tags: tagzebrafixture' >/dev/null
tap 'Tags for Edge Test App'
tap 'Remove tag'
tap 'tagzebrafixture'
wait_xy 'No matches. Tap Refresh if data has changed.' >/dev/null
echo 'PASS: search-result tag saved, found after a fresh process start, then removed without leaving search.'
