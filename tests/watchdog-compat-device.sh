#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 50 adb -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
api=$(a shell getprop ro.build.version.sdk | tr -d '\r')
[[ $api -ge 30 ]]
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edgeswitch-watchdog.xml >/dev/null && a exec-out cat /sdcard/edgeswitch-watchdog.xml; }
diag(){ dump >diagnostics/watchdog.xml || true; a shell dumpsys activity services "$pkg" >diagnostics/watchdog-services.txt || true; a shell dumpsys activity exit-info "$pkg" >diagnostics/watchdog-exits.txt || true; a shell logcat -d >diagnostics/watchdog-log.txt || true; a shell dumpsys window windows >diagnostics/watchdog-windows.txt || true; }
trap 'echo "Watchdog test failed at line $LINENO" >&2; diag' ERR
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
findxy(){ for _ in {1..10}; do xy "$1" && return; sleep .5; done; echo "Missing control: $1" >&2; return 1; }
tap(){ local p; p=$(findxy "$1"); a shell input tap $p; }
settings(){ a shell am start -W -f 0x04000000 -n "$pkg/.MainActivity" >/dev/null; }
clear_search(){ if xy 'Clear settings search' >/dev/null; then tap 'Clear settings search'; fi; }
search(){
  local target="$1" entered=false
  for attempt in {1..3}; do
    clear_search
    tap 'Search EdgeSwitch settings'
    sleep .5
    a shell input text "${target// /%s}"
    if dump | python3 -c 'import sys,xml.etree.ElementTree as E
expected=sys.argv[1].casefold()
sys.exit(0 if any(n.get("class")=="android.widget.EditText" and n.get("text","").casefold()==expected for n in E.parse(sys.stdin).iter("node")) else 1)' "$target"; then entered=true; break; fi
    echo "Retrying incomplete emulator settings search text"
  done
  [[ "$entered" == true ]]
  a shell input keyevent KEYCODE_BACK
}
pid(){ a shell pidof "$pkg" | tr -d '\r' || true; }
service(){ a shell dumpsys activity services "$pkg" | grep 'ServiceRecord.*SidebarService' >/dev/null; }
handle(){ a shell dumpsys window windows | python3 -c '
import re,sys
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read())[1:]:
 if "EdgeSwitch handle}" in w.splitlines()[0] and ("Surface: shown=true" in w or "mDrawState=HAS_DRAWN" in w):sys.exit(0)
sys.exit(1)
'; }
wait_handle(){ for _ in {1..45}; do handle && return; sleep .5; done; return 1; }
wait_armed(){ for _ in {1..50}; do if a shell logcat -d -s EdgeHonorWatchdog:I | grep -F 'Armed' >/dev/null;then return;fi; sleep 1;done;echo "Watchdog did not arm";return 1; }
start_engine(){ local path abi; path=$(a shell pm path "$pkg"|head -1|tr -d '\r');path=${path#package:};abi=$(a shell getprop ro.product.cpu.abi|tr -d '\r'); [[ "$abi" == x86_64 || "$abi" == x86 ]]; a shell "${path%/*}/lib/$abi/libporter.so"; }
# Start the real user-authorized, non-root embedded engine. No compatibility
# package or separately installed Shizuku is required for the watchdog.
python3 embedded-engine/smoke.py "dist/EdgeSwitch-1.0.76.apk" unused unused --release --own-only
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
settings
findxy 'Sidebar is off' >/dev/null
clear_search
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
# The customer's Android 14 report: connect to the embedded engine via the
# real Live Recents settings entry, and verify a real visible running card.
search 'set up live recents with shizuku'
# Search result navigates to History. The actual visible control is a second tap.
tap 'Set up Live Recents with Shizuku'
tap 'Set up Live Recents with Shizuku'
echo "API $api: opened actual Live Recents setup control"
verified=false
for _ in {1..28};do
 if dump | grep -F 'Shizuku verified without root.' >/dev/null; then verified=true;break;fi
 if dump | grep -F 'Shizuku didn’t return a usable live task list' >/dev/null;then
     echo "Built-in engine Live Recents setup failed on Android API $api";exit 1
 fi
 sleep .6
done
[[ "$verified" == true ]]
a shell logcat -d -s EdgeRecents:I | grep -F "Built-in engine task snapshot succeeded"
tap OK
clear_search
a install --no-incremental -r build/emulator-fixture.apk
a shell appops set "$pkg" GET_USAGE_STATS allow
open_panel(){
 local pos
 pos=$(a shell dumpsys window windows | python3 -c '
import re,sys
for window in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
 if not window.splitlines() or "EdgeSwitch handle}" not in window.splitlines()[0]: continue
 m=re.search(r"\b(?:frame|mFrame)=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",window)
 if m:
  l,t,r,b=map(int,m.groups());print((l+r)//2,(t+b)//2);sys.exit(0)
sys.exit("Missing sidebar handle")
')
 a shell input tap $pos
}
a shell input keyevent KEYCODE_HOME
wait_handle
open_panel
tap 'All apps'
if xy 'Show keyboard' >/dev/null; then tap 'Show keyboard'; else findxy 'Hide keyboard' >/dev/null; fi
a shell input text Edge%sTest%sApp
tap 'Edge Test App'
for _ in {1..25};do
 if a shell dumpsys activity activities | grep -E '(mResumedActivity|topResumedActivity)' | grep -F za.co.edgeswitch.testfixture;then break;fi
 sleep .5
done
a shell dumpsys activity activities | grep -E '(mResumedActivity|topResumedActivity)' | grep -F za.co.edgeswitch.testfixture
a shell input keyevent KEYCODE_HOME
wait_handle
open_panel
tap 'Recent'
found=false
for _ in {1..20};do
 if dump | python3 -c '
import sys,xml.etree.ElementTree as E
root=E.parse(sys.stdin).getroot()
for lv in root.iter("node"):
 if lv.get("class")!="android.widget.ListView":continue
 for row in lv:
  t=[x.get("text","") for x in row.iter("node")]
  if "Edge Test App" in t and "Running in background" in t and "●" in t:
   sys.exit(0)
sys.exit(1)
';then found=true;break;fi
 sleep .6
done
[[ "$found" == true ]]
echo "PASS API $api: built-in ADB engine enabled actual Live Recents and reported the real background fixture."
a exec-out screencap -p >diagnostics/live-recents.png
a shell input keyevent KEYCODE_HOME
settings
search 'shizuku watchdog' 
tap 'Shizuku watchdog'
findxy 'Turn on' >/dev/null
tap Close
a shell input keyevent KEYCODE_HOME
wait_handle
if a shell pidof "$pkg:honor_watchdog" >/dev/null; then echo 'Watchdog active by default';exit 1;fi
settings
search 'shizuku watchdog'
tap 'Shizuku watchdog'
tap 'Turn on'
tap Close
clear_search
a shell input keyevent KEYCODE_HOME
wait_armed
[[ "$(a shell id -u|tr -d '\r')" == 2000 ]]
[[ "$(a shell su 0 id -u|tr -d '\r')" == 0 ]]
helper=$(a shell pidof "$pkg:honor_watchdog" | tr -d '\r')
[[ "$helper" =~ ^[0-9]+$ ]]
old=$(pid);[[ "$old" =~ ^[0-9]+$ ]]
a shell input keyevent KEYCODE_SLEEP
# Let the screen-off broadcast finish before simulating an unambiguous process death.
sleep 2
a shell su 0 kill -9 "$old"
if [[ $api -lt 35 ]]; then a shell su 0 test -d "/proc/$helper"; fi
new=
for _ in {1..65}; do new=$(pid); if [[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]] && service; then break;fi; sleep 1;done
[[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]]
service
if [[ $api -ge 35 ]]; then
 a shell logcat -d -s EdgeHonorWatchdog:I | grep -E 'System restored sidebar|Recovery token delivered'
else
 a shell logcat -d -s EdgeHonorWatchdog:I | grep -F 'Recovery token delivered'
fi
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
wait_handle
settings
findxy 'Sidebar is on' >/dev/null
echo "PASS API $api: actual watchdog-enabled sidebar restored after unexpected process death."
# Explicit app Stop and opt-out must not be silently overridden.
search 'stop edgeswitch';tap 'Stop EdgeSwitch';findxy 'Sidebar is off' >/dev/null
sleep 15
if service;then echo 'Restart after manual stop';exit 1;fi
clear_search
a shell logcat -c
tap 'Start EdgeSwitch';findxy 'Sidebar is on' >/dev/null
wait_armed
search 'shizuku watchdog';tap 'Shizuku watchdog';tap 'Turn off';findxy 'Turn on' >/dev/null;tap Close
findxy 'Sidebar is on' >/dev/null
for _ in {1..20}; do if ! a shell pidof "$pkg:honor_watchdog" >/dev/null;then break;fi;sleep .5;done
if a shell pidof "$pkg:honor_watchdog" >/dev/null;then echo 'Helper remained active after opt-out';exit 1;fi
a shell logcat -c
tap 'Shizuku watchdog';tap 'Turn on';tap Close
clear_search
wait_armed
# Force-stop while active. A stopped app may not be brought back.
a shell input keyevent KEYCODE_HOME
a shell am force-stop "$pkg"
sleep 20
if service||handle;then echo 'Restart after Android Force stop';exit 1;fi
a shell dumpsys package "$pkg" | grep -F 'stopped=true'
settings
findxy 'Sidebar is off' >/dev/null
clear_search
start_engine || true
a shell logcat -c
tap 'Start EdgeSwitch';findxy 'Sidebar is on' >/dev/null
wait_armed
# Force-stop during watchdog grace period (after unintentional process death).
a shell input keyevent KEYCODE_HOME
old=$(pid);[[ "$old" =~ ^[0-9]+$ ]]
a shell su 0 kill -9 "$old"
sleep 2
a shell am force-stop "$pkg"
sleep 20
if service||handle;then echo 'Restart after force-stop during recovery grace';exit 1;fi
a shell dumpsys package "$pkg" | grep -F 'stopped=true'
echo "PASS API $api: manual Stop, opt-out, force-stop and force-stop while recovery is pending remain effective."
diag
