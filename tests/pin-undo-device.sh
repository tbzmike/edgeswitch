#!/usr/bin/env bash
# Disposable emulator only. Uses a synthetic installed app.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /sdcard/edgeswitch-pin-undo-test.xml; a shell uiautomator dump /sdcard/edgeswitch-pin-undo-test.xml >/dev/null 2>&1 || return; a exec-out cat /sdcard/edgeswitch-pin-undo-test.xml; }
diag(){
    dump > diagnostics/pin-undo-ui.xml || true
    a shell dumpsys window windows > diagnostics/pin-undo-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/pin-undo-crashes.txt || true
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
  echo "Pin undo test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(waitxy "$1"); a shell input tap $p; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; panel; }
hold(){
  local x y
  read -r x y <<< "$(waitxy "$1")"
  a shell input swipe "$x" "$y" "$x" "$y" 750
}
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm enable --user 0 za.co.edgeswitch.testfixture
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
tap 'Search apps & settings'
a shell input text 'Edge%sTest%sApp'
waitxy 'Edge Test App' >/dev/null
hold 'Edge Test App'
tap Pin
tap 'Clear search'
tap Pinned
hold 'Edge Test App'
tap Unpin
waitxy Undo >/dev/null
if xy 'Edge Test App' >/dev/null; then echo 'Removed pin remains visible' >&2; exit 1; fi
tap Undo
waitxy 'Edge Test App' >/dev/null
a shell am force-stop "$pkg"
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
tap Pinned
waitxy 'Edge Test App' >/dev/null
panel
echo 'PASS: removed app pin disappeared, Undo restored it, and it survived a fresh process.'
