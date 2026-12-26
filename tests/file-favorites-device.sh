#!/usr/bin/env bash
# Disposable emulator only. Uses a synthetic SAF provider, not user files.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /sdcard/edgeswitch-favorites-test.xml; a shell uiautomator dump /sdcard/edgeswitch-favorites-test.xml >/dev/null 2>&1 || return; a exec-out cat /sdcard/edgeswitch-favorites-test.xml; }
diag(){
    dump > diagnostics/favorites-ui.xml || true
    a shell dumpsys window windows > diagnostics/favorites-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/favorites-crashes.txt || true
}
trap diag ERR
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
  echo "Favorites test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(waitxy "$1"); a shell input tap $p; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; scroll_sidebar_tabs forward; scroll_sidebar_tabs forward; tap Files; panel; }
hold(){
  local x y
  read -r x y <<< "$(waitxy "$1")"
  a shell input swipe "$x" "$y" "$x" "$y" 750
}
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
open_panel
tap 'Choose folder'
if ! xy 'EdgeSwitch QA files' >/dev/null; then
  tap 'Show roots|Open navigation drawer|Show navigation drawer'
fi
tap 'EdgeSwitch QA files'
tap 'Use this folder'
tap 'Allow'

hold 'Alpha.md'
waitxy 'Open with' >/dev/null
tap 'Add to favorites'
hold '▸  Clips'
tap 'Add to favorites'
tap Favorites
waitxy '2 favorites' >/dev/null
panel
a shell am force-stop "$pkg"
open_panel
tap Favorites
waitxy '2 favorites' >/dev/null
tap 'Alpha.md'
waitxy 'Alpha QA note*' >/dev/null
tap 'Back to favorites'
tap '▸  Clips'
waitxy 'Subnote.md' >/dev/null
tap Up
tap Favorites
hold 'Alpha.md'
tap 'Remove favorite'
waitxy '1 favorite' >/dev/null
if xy 'Alpha.md' >/dev/null; then echo 'Removed favorite remains visible' >&2; exit 1; fi
tap Undo
waitxy '2 favorites' >/dev/null
dump | python3 -c '
import sys, xml.etree.ElementTree as ET
t=[n.get("text") for n in ET.parse(sys.stdin).iter("node")]
assert t.index("▸  Clips") < t.index("Alpha.md"), t
'
hold 'Alpha.md'
tap 'Remove favorite'
waitxy '1 favorite' >/dev/null
tap 'Dismiss undo'
echo 'PASS: Undo returned the same file favorite to its original position.'
tap 'Files options'
tap Defaults
tap 'Forget chosen folder'
waitxy 'Choose original folder|Folder · *' >/dev/null
tap '▸  Clips'
waitxy 'Choose the original folder to open this favorite:*' >/dev/null
panel
echo 'PASS: file/folder favorites survive process restart, open read-only, remove cleanly, and cannot open after the tree grant is forgotten.'
