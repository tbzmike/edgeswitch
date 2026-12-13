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
a install --no-incremental build/dhizuku-test.apk
a shell dpm set-device-owner --user 0 com.rosan.dhizuku/.server.DhizukuDAReceiver
a shell dumpsys device_policy > diagnostics/device-policy.txt
grep -F 'com.rosan.dhizuku/.server.DhizukuDAReceiver' diagnostics/device-policy.txt
settings
tap 'Search EdgeSwitch settings'
a shell input text dhizuku%sfreezer
tap 'Dhizuku freezer'
tap 'Connect Dhizuku'
tap Connect
done_grant=false
for _ in {1..22};do
 if dump | grep -q 'Dhizuku connected';then done_grant=true;break;fi
 for ok in 'Allow' 'Grant' 'Grant permission' 'Always allow' 'Allow all the time';do
    if pos=$(xy "$ok");then a shell input tap $pos;break;fi
 done
 sleep .5
done
[[ "$done_grant" == true ]]
fixture=za.co.edgeswitch.testfixture
tap 'Find a user app'
a shell input text "$fixture"
a shell input keyevent KEYCODE_BACK
tap 'Edge Test App'
tap Freeze
waitxy 'Edge Test App · Frozen' >/dev/null
a shell dumpsys package "$fixture" > diagnostics/fixture-hidden.txt
grep -E 'User 0:.*hidden=true' diagnostics/fixture-hidden.txt
echo 'PASS: real Dhizuku set application hidden and EdgeSwitch kept the frozen app discoverable.'
a shell am force-stop "$pkg"
settings
tap 'Search EdgeSwitch settings'
a shell input text dhizuku%sfreezer
tap 'Dhizuku freezer'
waitxy 'Edge Test App · Frozen' >/dev/null
tap 'Edge Test App · Frozen'
tap 'Defrost and open'
for _ in {1..12};do
 a shell dumpsys activity activities > diagnostics/fixture-current-activity.txt
 if grep -E '(mResumedActivity|topResumedActivity)' diagnostics/fixture-current-activity.txt|grep -F "$fixture";then break;fi
 sleep .5
done
grep -E '(mResumedActivity|topResumedActivity)' diagnostics/fixture-current-activity.txt|grep -F "$fixture"
a shell dumpsys package "$fixture" > diagnostics/fixture-visible.txt
grep -E 'User 0:.*hidden=false' diagnostics/fixture-visible.txt
echo 'PASS: the frozen list survived EdgeSwitch restart, and Dhizuku defrosted and opened the fixture without root.'
