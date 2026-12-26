#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 50 adb -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
api=$(a shell getprop ro.build.version.sdk | tr -d '\r')
[[ $api -ge 30 ]]
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edgeswitch-watchdog.xml >/dev/null && a exec-out cat /sdcard/edgeswitch-watchdog.xml; }
diag(){ dump >diagnostics/watchdog.xml || true; a shell dumpsys activity services "$pkg" >diagnostics/watchdog-services.txt || true; a shell dumpsys activity exit-info "$pkg" >diagnostics/watchdog-exits.txt || true; a shell logcat -d >diagnostics/watchdog-log.txt || true; }
trap 'echo "Engine dormancy test failed at line $LINENO" >&2; diag' ERR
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
search(){ clear_search; tap 'Search EdgeSwitch settings'; a shell input text "${1// /%s}"; a shell input keyevent KEYCODE_BACK; }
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

python3 embedded-engine/smoke.py "dist/EdgeSwitch-1.0.82.apk" unused unused --release --own-only
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
settings
clear_search
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
search 'disable built-in engine'
tap 'Disable built-in engine'
tap 'Cancel'
[[ -n "$(a shell pidof edgeswitch_engine_server | tr -d '\r')" ]]
tap 'Disable built-in engine'
tap 'Disable'
for _ in {1..55}; do
    if ! a shell pidof edgeswitch_engine_server >/dev/null && ! a shell pidof "$pkg:engine" >/dev/null; then break;fi
    sleep 1
done
if a shell pidof edgeswitch_engine_server >/dev/null || a shell pidof "$pkg:engine" >/dev/null; then
  echo "Engine process or privileged server remained live"; exit 1
fi
service
a shell input keyevent KEYCODE_HOME
wait_handle
# Native endpoint is disabled: a third party binder request cannot wake it.
a shell am broadcast -a za.co.edgeswitch.sidebar.engine.action.REQUEST_BINDER -p "$pkg"
sleep 5
if a shell pidof "$pkg:engine" >/dev/null;then echo "Disabled engine awakened by binder request";exit 1;fi
settings
findxy 'Sidebar is on' >/dev/null
search 'device setup'
tap 'Device setup'
# External Shizuku must remain usable without starting the built-in manager.
a install --no-incremental -r build/shizuku-next.apk
a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so'
sleep 3
settings
search 'privileged engine'
tap 'Built-in privileged engine'
findxy 'External Shizuku is running' >/dev/null
tap OK
if a shell pidof edgeswitch_engine_server >/dev/null || a shell pidof "$pkg:engine" >/dev/null; then
    echo "External Shizuku started the built-in engine";exit 1
fi
echo "PASS: confirmed disabling stops actual native server and engine process; sidebar stays alive; external Shizuku does not wake the disabled engine."
diag
