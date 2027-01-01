#!/usr/bin/env bash
# An Android emulator with the synthetic reader installed. No actual user app list.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 29 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){
    a shell uiautomator dump /sdcard/es-app-list.xml >/dev/null
    a exec-out cat /sdcard/es-app-list.xml
}
trap 'dump > diagnostics/app-inventory-ui.xml || true; a shell logcat -d -s AndroidRuntime:E > diagnostics/app-inventory-crash.txt || true' ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
  if len(sys.argv)>2 and n.get("class")!=sys.argv[2]: continue
  if sys.argv[1].casefold() in ((n.get("text") or "").casefold(),(n.get("content-desc") or "").casefold()):
    x,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    if r>x and b>t: print((x+r)//2,(t+b)//2); break
else: sys.exit(1)
' "$@";}
tap(){ local p; for _ in {1..6}; do if p=$(xy "$@"); then a shell input tap $p; return; fi; sleep .45; done; return 1; }
a shell rm -f /sdcard/Download/EdgeSwitch-app-list.txt /sdcard/Documents/EdgeSwitch-app-list.txt
a shell pm disable-user --user 0 "$fixture"
a shell am force-stop "$pkg"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -n "$pkg/.MainActivity"
source "$(dirname "$0")/finish-whats-new-guide.sh"
finish_whats_new_guide a
tap 'Search EdgeSwitch settings'
a shell input text 'Export%sapp%slist'
a shell input keyevent KEYCODE_BACK
xy 'Export app list' 'android.widget.EditText' >/dev/null
tap 'Export app list' 'android.widget.TextView'
# Settings search reveals the actual button; clicking it exports the real list.
tap 'Export app list' 'android.widget.TextView'
tap 'Save'
found=
for _ in {1..16}; do
    found=$(a shell 'find /sdcard/Download /sdcard/Documents -name EdgeSwitch-app-list.txt -type f 2>/dev/null || true' | tr -d '\r' | head -1)
    if [[ -n "$found" ]] && a shell test -s "$found"; then break; fi
    sleep .4
done
[[ -n "$found" ]]
a exec-out cat "$found" > diagnostics/app-inventory-fixture.txt
grep -Fx $'App name\tPackage name\tVersion\tVersion code\tApp type\tPackage state' diagnostics/app-inventory-fixture.txt
grep -F $'za.co.edgeswitch.filehandler\t' diagnostics/app-inventory-fixture.txt | grep -F $'User\tDisabled/frozen'
grep -F $'za.co.edgeswitch.sidebar\t' diagnostics/app-inventory-fixture.txt | grep -F $'User\tEnabled'
a shell pm enable --user 0 "$fixture"
echo 'PASS: Settings exports a local app inventory including the enabled app and a disabled fixture.'
