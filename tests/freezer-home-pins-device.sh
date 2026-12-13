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
 a shell uiautomator dump /sdcard/home-pins.xml >/dev/null &&
 a exec-out cat /sdcard/home-pins.xml
}
trap 'dump >diagnostics/home-pins.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/home-pins-crash.txt || true; a shell dumpsys window windows >diagnostics/home-pins-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and n.get("text")!=sys.argv[1] and sys.argv[1] not in ("Search EdgeSwitch settings","Search app or package","PIN area"): continue
 if (n.get("text") or "").casefold() in (sys.argv[1].casefold(), ("✓ "+sys.argv[1]).casefold()) or n.get("content-desc")==sys.argv[1]:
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
 a shell am start -W -f 0x04000000 -n "$pkg/.MainActivity" >/dev/null
}
trap 'a shell locksettings clear --old 4826 >/dev/null 2>&1 || true' EXIT
long(){
 local p x y
 p=$(waitxy "$1"); read -r x y <<< "$p"
 a shell input swipe "$x" "$y" "$x" "$y" 850
}
manager(){
 settings
 if p=$(xy 'Clear settings search');then a shell input tap $p;fi
 tap 'Search EdgeSwitch settings'
 a shell input text manage%suser%sand%ssystem%sapps
 tap 'Manage user and system apps'
 scrolltap 'Manage user and system apps'
}
approve(){
 for _ in {1..5};do
  for label in 'Add automatically' 'Add to Home screen' 'Add to home screen' 'Add';do
   if p=$(xy "$label");then a shell input tap $p;return;fi
  done
 done
 echo "Launcher’s pin confirmation button wasn’t found" >&2; return 1
}
a install --no-incremental -r "$2"
a shell pm clear "$pkg"
a install --no-incremental -r "$1"
a install --no-incremental -r build/emulator-fixture.apk
a install --no-incremental -r build/emulator-split-fixture.apk
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
waitxy 'Sidebar, expanded' >/dev/null
tap 'Collapse all tabs'
waitxy 'Sidebar, collapsed' >/dev/null
tap 'Appearance'
waitxy 'Appearance, expanded' >/dev/null
tap 'Close all tabs'
sleep 1
if a shell dumpsys activity activities | grep -Ei '(topResumedActivity|mResumedActivity).*za.co.edgeswitch.sidebar/.MainActivity';then
 echo 'Close all tabs did not dismiss Settings' >&2;exit 1
fi
echo 'PASS: Collapse all leaves Settings open, and Close all dismisses the Settings page.'
a shell pm disable-user --user 0 za.co.edgeswitch.splitfixture
manager
tap 'Search app or package'
a shell input text za.co.edgeswitch.testfixture
a shell input keyevent KEYCODE_BACK
long 'Edge Test App'
tap 'Add to Home screen'
approve
a shell input keyevent KEYCODE_HOME
tap 'Edge Test App'
waitxy 'Edge Test App opened' >/dev/null
echo 'PASS: a previously enabled user app pins to Home and launches.'
manager
tap 'Search app or package'
a shell input text za.co.edgeswitch.splitfixture
a shell input keyevent KEYCODE_BACK
long 'Edge Pair App'
tap 'Add to Home screen'
approve
a shell pm list packages -d --user 0 za.co.edgeswitch.splitfixture | grep -F 'package:za.co.edgeswitch.splitfixture'
a shell input keyevent KEYCODE_HOME
tap 'Edge Pair App'
waitxy 'Allow one-tap enable with Shizuku' >/dev/null
echo 'PASS: a frozen user app pins without being unfrozen, and opening the Home shortcut reaches EdgeSwitch’s thaw flow.'
manager
a shell locksettings set-pin 4826
tap 'System apps'
if p=$(xy 'Use PIN');then a shell input tap $p;fi
tap 'PIN area'
a shell input text 4826
a shell input keyevent KEYCODE_ENTER
tap 'Search app or package'
a shell input text com.android.settings
a shell input keyevent KEYCODE_BACK
long 'Settings'
tap 'Add to Home screen'
approve
a shell input keyevent KEYCODE_HOME
tap 'Settings'
for _ in {1..10};do
  a shell dumpsys activity activities > diagnostics/system-pin-task.txt
  if grep -E '(topResumedActivity|mResumedActivity).*com.android.settings' diagnostics/system-pin-task.txt;then break;fi
  sleep .4
done
grep -E '(topResumedActivity|mResumedActivity).*com.android.settings' diagnostics/system-pin-task.txt
echo 'PASS: Android Settings, a system app, can also be pinned and opened after the system-tab credential check.'
