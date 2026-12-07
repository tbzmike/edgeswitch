#!/usr/bin/env bash
# Disposable Android emulator; no root grant or real archived notifications needed.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){
 a shell rm -f /sdcard/edgeswitch-archive-float.xml
 a shell uiautomator dump /sdcard/edgeswitch-archive-float.xml >/dev/null 2>&1 || return
 a exec-out cat /sdcard/edgeswitch-archive-float.xml
}
diag(){
 dump > diagnostics/archive-float-ui.xml || true
 a shell dumpsys window windows > diagnostics/archive-float-windows.txt || true
 a shell logcat -d -s AndroidRuntime:E > diagnostics/archive-float-crashes.txt || true
}
trap diag ERR
xy(){
 dump | python3 -c '
import sys,re,xml.etree.ElementTree as E
q=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
    if q in tuple(n.get(k,"").casefold() for k in ("text","content-desc")):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y: print((r+x)//2,(b+y)//2);break
else: sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){
 for _ in {1..12}; do if xy "$1"; then return; fi; sleep .5; done
 echo "Missing archive UI: $1" >&2;return 1
}
tap(){ local pt;pt=$(waitxy "$1");a shell input tap $pt; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
secure_panel(){
 a shell dumpsys window windows | python3 -c '
import sys,re
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
    if "EdgeSwitch panel}" in w.splitlines()[0] and "SECURE" in w: break
else: sys.exit("Archive overlay is not secure")
'
}
a install -r --no-incremental "$1"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
tap 'Notification archive'
waitxy 'Search notification text' >/dev/null
panel
secure_panel
tap 'Archive options'
waitxy 'Archive options' >/dev/null
tap 'Back'
tap 'Search notification text'
a shell input text 'archiveqa'
waitxy archiveqa >/dev/null
# A hardware Back can close the embedded viewer when the test's IME is already hidden.
# Use the explicit screen control; this verifies the mode switch without an IME race.
tap 'Open notification archive fullscreen'
waitxy archiveqa >/dev/null
! panel
tap 'Return to floating notification archive'
waitxy archiveqa >/dev/null
panel
secure_panel
tap 'Back to EdgeSwitch panel'
waitxy 'Notification archive' >/dev/null
panel
echo 'PASS: archive opens in a secure floating panel; optional full screen returns to the same query.'
