#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 25 adb -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edgeswitch-honor.xml >/dev/null && a exec-out cat /sdcard/edgeswitch-honor.xml; }
diagnose(){
 echo "HONOR recovery test failed at line $1" >&2
 dump >diagnostics/honor-recovery.xml || true
 a shell dumpsys activity services "$pkg" >diagnostics/honor-recovery-services.txt || true
 a shell dumpsys activity exit-info "$pkg" >diagnostics/honor-recovery-exits.txt || true
 a shell logcat -d >diagnostics/honor-recovery-log.txt || true
}
trap 'diagnose "$LINENO"' ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
 if n.get("class")=="android.widget.EditText" and needle!="search edgeswitch settings":continue
 if n.get("text","").casefold()==needle or n.get("content-desc","").casefold()==needle:
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:print((l+r)//2,(t+b)//2);sys.exit(0)
sys.exit(1)
' "$1" 2>/dev/null; }
findxy(){ for _ in {1..6}; do xy "$1" && return; sleep .5; done; echo "Missing control: $1" >&2; return 1; }
tap(){ local p; p=$(findxy "$1"); a shell input tap $p; }
settings(){ a shell am start -W -n "$pkg/.MainActivity" >/dev/null; }
pid(){ a shell pidof "$pkg" | tr -d '\r' || true; }
service(){ a shell dumpsys activity services "$pkg" | grep 'ServiceRecord.*SidebarService' >/dev/null; }
handle(){ a shell dumpsys window windows | python3 -c '
import re,sys
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read())[1:]:
 if "EdgeSwitch handle}" in w.splitlines()[0] and ("Surface: shown=true" in w or "mDrawState=HAS_DRAWN" in w):sys.exit(0)
sys.exit(1)
'; }
wait_handle(){ for _ in {1..30}; do handle && return; sleep .5; done; return 1; }
# Other manufacturers' signed-build regression already passed; now isolate the simulated HONOR path.
a uninstall "$pkg" >/dev/null || true
a install --no-incremental build/emulator-honor-recovery.apk
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
settings
findxy 'Skip setup for now' >/dev/null
tap 'Skip setup for now'
findxy 'Start EdgeSwitch' >/dev/null
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
# Settings status is accessible and reflects the actual manufacturer-specific policy.
tap 'Search EdgeSwitch settings'
a shell input text honor%sbackground
a shell input keyevent KEYCODE_BACK
tap 'HONOR background protection'
findxy 'HONOR background protection' >/dev/null
tap Close
a shell input keyevent KEYCODE_HOME
wait_handle
old=$(pid);[[ "$old" =~ ^[0-9]+$ ]]
# Root on disposable Google APIs emulator is used solely to simulate a non-force-stop process death.
a root
a wait-for-device
[[ "$(a shell id -u | tr -d '\r')" == 0 ]]
a shell input keyevent KEYCODE_SLEEP
sleep 1
a shell kill -9 "$old"
new=
for _ in {1..70}; do
 new=$(pid)
 if [[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]] && service; then break; fi
 sleep 1
done
[[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]]
service
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
wait_handle
settings
findxy 'Sidebar is on' >/dev/null
# Deliberate stop must cancel sticky recovery and leave the handle gone.
if xy 'Clear settings search' >/dev/null; then tap 'Clear settings search'; fi
tap 'Search EdgeSwitch settings'
a shell input text stop%sedgeswitch
a shell input keyevent KEYCODE_BACK
tap 'Stop EdgeSwitch'
findxy 'Sidebar is off' >/dev/null
sleep 10
if service; then echo 'Sidebar restarted after deliberate Stop' >&2;exit 1;fi
if handle; then echo 'Handle reappeared after deliberate Stop' >&2;exit 1;fi
tap 'Clear settings search'
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
a shell input keyevent KEYCODE_HOME
a shell am force-stop "$pkg"
sleep 10
if service; then echo 'Sidebar restarted after Android force-stop' >&2;exit 1;fi
settings
findxy 'Sidebar is off' >/dev/null
echo 'PASS: simulated HONOR identity, genuine process death during screen-off, OS sticky recreation with new PID, handle on wake, manual Stop and Android force-stop respected.'
