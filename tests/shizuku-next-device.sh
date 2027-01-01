#!/usr/bin/env bash
# Dedicated Android emulator: exercise an in-place upgrade and the real settings/overlay.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
ADB=${ADB:-adb}
a(){ timeout 25 "$ADB" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
dump(){
 a shell uiautomator dump /sdcard/providers.xml >/dev/null &&
 a exec-out cat /sdcard/providers.xml
}
trap 'dump >diagnostics/providers.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/providers-crash.txt || true; a shell dumpsys window windows >diagnostics/providers-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1] not in ("Find a user app","Search EdgeSwitch settings"): continue
 if (n.get("text") or "").casefold() in (sys.argv[1].casefold(), ("✓ "+sys.argv[1]).casefold()) or n.get("content-desc")==sys.argv[1] or (n.get("text") or "").partition("\n")[0]==sys.argv[1]:
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:
   print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){ for _ in {1..6};do if xy "$1";then return;fi; sleep .45;done;echo "Missing: $1" >&2;return 1; }
tap(){ local p;p=$(waitxy "$1");a shell input tap $p; }
scroll(){
 local dims w h dims2
 dims=$(a shell wm size | tr -d '\r' | tail -1 | grep -oE '[0-9]+x[0-9]+')
 w=${dims%x*};h=${dims#*x}
 a shell input swipe "$((w/2))" "$((h*4/5))" "$((w/2))" "$((h/3))" 420
}
scrolltap(){
 local p
 for _ in {1..5};do
   if p=$(xy "$1"); then a shell input tap $p; return; fi
   scroll
 done
 echo "Missing after scrolling: $1" >&2;return 1
}
settings(){
 a shell am start -W -n "$pkg/.MainActivity" >/dev/null
}
a install --no-incremental -r "$2"
a shell pm clear "$pkg"
a install --no-incremental -r "$1"
a install --no-incremental -r build/emulator-fixture.apk
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
a install --no-incremental build/shizuku-next.apk
[[ "$(a shell id -u | tr -d '\r')" == 2000 ]]
manager=moe.shizuku.privileged.api
if ! a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-next-start.txt; then
  a shell monkey -p "$manager" -c android.intent.category.LAUNCHER 1 >/dev/null
  for _ in {1..20}; do
    a shell test -r /sdcard/Android/data/moe.shizuku.privileged.api/start.sh && break
    sleep .5
  done
  a shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh >> diagnostics/shizuku-next-start.txt
fi
settings
tap 'Search EdgeSwitch settings'
a shell input text set%sup%slive%srecents%swith%sshizuku
tap 'Set up Live Recents with Shizuku'
scrolltap 'Set up Live Recents with Shizuku'
verified=false
for _ in {1..22};do
 if dump | grep -F 'Shizuku verified without root.' >/dev/null; then verified=true;break;fi
 for ok in 'Allow' 'Allow all the time' 'Always allow' 'Allow only this time'; do
    if pos=$(xy "$ok"); then a shell input tap $pos;break;fi
 done
 sleep .5
done
[[ "$verified" == true ]]
echo 'PASS: Shizuku Next used the existing EdgeSwitch Live Recents setup without root.'

if [[ ${TEST_FREEZE_ALL_COMBINED:-0} == 1 ]]; then
    source tests/freeze-all-combined.sh
fi
