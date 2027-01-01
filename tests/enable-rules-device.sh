#!/usr/bin/env bash
# Disposable emulator only. Tests user-selected enable rules on a disposable emulator.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
handler=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /sdcard/edgeswitch-files-test.xml; a shell uiautomator dump /sdcard/edgeswitch-files-test.xml >/dev/null 2>&1 || return; a exec-out cat /sdcard/edgeswitch-files-test.xml; }
diag(){
    dump > diagnostics/enable-rules-ui.xml || true
    a shell dumpsys window windows > diagnostics/enable-rules-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/enable-rules-crashes.txt || true
}
trap diag ERR
xy(){
  dump | python3 -c '
import re, sys, xml.etree.ElementTree as ET
need=sys.argv[1].casefold().split("|")
for n in ET.parse(sys.stdin).iter("node"):
    if n.get("class")=="android.widget.EditText" and need==["edge test app"]: continue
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

fixture=za.co.edgeswitch.testfixture
helper=za.co.edgeswitch.filehandler
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a install -r --no-incremental "$3"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell pm enable --user 0 "$fixture"
a shell pm disable-user --user 0 "$helper"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -n "$pkg/.MainActivity"
for _ in {1..3}; do
    if xy 'Enable rules' >/dev/null; then break; fi
    a shell input swipe 540 1420 540 720 400
done
tap 'Enable rules'
tap 'Add enable rule'
tap 'Search name, package or tags'
a shell input text za.co.edgeswitch.testfixture
tap 'Edge Test App'
tap 'Search name, package or tags'
a shell input text za.co.edgeswitch.filehandler
tap 'Not selected: Fixture Text Reader, za.co.edgeswitch.filehandler, Disabled'
tap 'Save rule'
waitxy 'Edit rule: Edge Test App · za.co.edgeswitch.testfixture' >/dev/null
a shell am force-stop "$pkg"
a shell am start -W -n "$pkg/.MainActivity"
for _ in {1..3}; do
    if xy 'Enable rules' >/dev/null; then break; fi
    a shell input swipe 540 1420 540 720 400
done
tap 'Enable rules'
waitxy 'Edit rule: Edge Test App · za.co.edgeswitch.testfixture' >/dev/null
a shell am force-stop "$pkg"
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
tap 'Search apps & settings'
a shell input text 'Edge%sTest%sApp'
tap 'Edge Test App'
sleep 2
if xy 'Edge Test App opened' >/dev/null; then
    echo 'Rule owner launched despite an unmet helper rule' >&2; exit 1
fi
waitxy 'Search apps & settings' >/dev/null
a shell pm list packages -d | tr -d '\r' | grep -Fx "package:$helper"
echo 'PASS: configured a rule for a disabled helper, persisted it, kept the owner closed, and left the helper unchanged without enable permission.'
