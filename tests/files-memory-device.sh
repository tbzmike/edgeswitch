#!/usr/bin/env bash
# Disposable emulator only. Tests the floating Files view against disposable synthetic shared storage.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
handler=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /sdcard/edgeswitch-files-test.xml; a shell uiautomator dump /sdcard/edgeswitch-files-test.xml >/dev/null 2>&1 || return; a exec-out cat /sdcard/edgeswitch-files-test.xml; }
diag(){
    dump > diagnostics/files-memory-ui.xml || true
    a shell dumpsys window windows > diagnostics/files-memory-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/files-memory-crashes.txt || true
}
trap diag ERR
source tests/sidebar-tab-navigation.sh
xy(){
  dump | python3 -c '
import re, sys, xml.etree.ElementTree as ET
need=sys.argv[1].casefold().split("|")
for n in ET.parse(sys.stdin).iter("node"):
    vals=[n.get(k,"").casefold() for k in ("text","content-desc")]
    if any(any(v.startswith(p[:-1]) if p.endswith("*") else v==p for v in vals) for p in need):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y: print((x+r)//2,(y+b)//2); break
else: sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){
  for _ in {1..12}; do if xy "$1"; then return; fi; sleep .6; done
  echo "Files test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(waitxy "$1"); a shell input tap $p; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; scroll_sidebar_tabs forward; scroll_sidebar_tabs forward; waitxy "Pinned|All apps|Files" >/dev/null; for _ in {1..4}; do if xy Files >/dev/null; then tap Files; panel; return; fi; scroll_sidebar_tabs forward; done; return 1; }
a install -r --no-incremental "$1"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell mkdir -p /sdcard/Documents/ResumeFolder
a shell 'printf "short" > /sdcard/Documents/ResumeFolder/Small.txt'
a shell 'printf "much longer text" > /sdcard/Documents/ResumeFolder/Large.txt'
a shell 'printf "media" > /sdcard/Documents/ResumeFolder/Excluded.mp3'
open_panel
tap '▸  Documents'
tap '▸  ResumeFolder'
waitxy Small.txt >/dev/null
tap 'Files options'
tap 'Type: All'
tap Documents
tap 'Files options'
tap 'Sort: Name'
tap Size
tap 'Files options'
tap 'Ascending; switch to descending'
waitxy Large.txt >/dev/null
order(){
    dump | python3 -c '
import sys, xml.etree.ElementTree as ET
t=[n.get("text") for n in ET.parse(sys.stdin).iter("node")]
assert t.index("Large.txt") < t.index("Small.txt"), t
assert "Excluded.mp3" not in t, t
'
}
order
tap 'Search files'
tap 'Search files and folders'
a shell input text Large
tap Search
waitxy Large.txt >/dev/null
if xy Small.txt; then echo "Search still shows an unmatched file"; exit 1; fi
a shell am force-stop "$pkg"
open_panel
waitxy 'Internal storage / Documents / ResumeFolder' >/dev/null
tap 'Files options'
waitxy 'Type: Documents' >/dev/null
waitxy 'Sort: Size' >/dev/null
waitxy 'Descending; switch to ascending' >/dev/null
a shell input keyevent KEYCODE_BACK
order
tap 'Storage home'
waitxy 'Internal storage' >/dev/null
tap 'Files options'
waitxy 'Type: Documents' >/dev/null
waitxy 'Sort: Size' >/dev/null
waitxy 'Descending; switch to ascending' >/dev/null
a shell input keyevent KEYCODE_BACK
a shell am force-stop "$pkg"
open_panel
waitxy 'Internal storage' >/dev/null
tap 'Files options'
waitxy 'Type: Documents' >/dev/null
a shell input keyevent KEYCODE_BACK
echo 'PASS: reopened at the saved folder with filter and descending sort; the search query was not restored; Storage home kept filter and sort.'
tap 'Files options'
tap 'Type: Documents'
tap All
tap '▸  Documents'
tap '▸  ResumeFolder'
waitxy Small.txt >/dev/null
a shell am force-stop "$pkg"
a shell rm -rf /sdcard/Documents/ResumeFolder
open_panel
waitxy 'Internal storage' >/dev/null
waitxy '▸  Documents' >/dev/null
panel
echo 'PASS: a removed last folder falls back to internal storage root.'
