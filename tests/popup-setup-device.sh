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
 a shell uiautomator dump /sdcard/popup-setup.xml >/dev/null &&
 a exec-out cat /sdcard/popup-setup.xml
}
trap 'dump >diagnostics/popup-setup.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/popup-setup-crash.txt || true; a shell dumpsys window windows >diagnostics/popup-setup-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and n.get("content-desc")!=sys.argv[1] and sys.argv[1] not in ("Search EdgeSwitch settings","Find an app to test"): continue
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
handle(){
 local pos
 pos=$(a shell dumpsys window windows | python3 -c '
import re,sys
for window in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
 if "EdgeSwitch handle}" not in window.splitlines()[0]: continue
 match=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",window)
 if match:
  l,t,r,b=map(int,match.groups())
  print((l+r)//2,(t+b)//2)
  break
else: sys.exit("Missing sidebar handle")
') || return 1
 read -r hx hy <<<"$pos"
 a shell input tap "$hx" "$hy"
}

settings(){
 a shell am start -W -f 0x10008000 -n "$pkg/.MainActivity" >/dev/null
}
absent(){
 local label=$1
 if xy "$label" >/dev/null; then echo "Unexpected control: $label" >&2; return 1; fi
}
open_from_handle(){
 for _ in {1..8}; do if handle; then return; fi; sleep .4; done
 return 1
}
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a install -r --no-incremental "$1"
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
waitxy 'Search EdgeSwitch settings' >/dev/null
absent 'Set up EdgeSwitch'
echo 'PASS: upgrading an existing installation does not force first-run setup.'
a uninstall "$pkg"
a install -r --no-incremental "$1"
a install -r --no-incremental build/emulator-fixture.apk
a install -r --no-incremental build/web-recents-fixture.apk
a shell cmd role add-role-holder --user 0 android.app.role.BROWSER za.co.edgeswitch.webrecentsfixture 0 || true
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
settings
if xy 'Welcome to EdgeSwitch' >/dev/null; then
 scrolltap 'Shizuku and device features'
 from_guide=true
else from_guide=false; fi
waitxy 'Set up EdgeSwitch' >/dev/null
waitxy 'Shizuku first'  >/dev/null
dump | grep -F 'Scan 1 complete' >/dev/null
tap 'Rescan device features'
dump | grep -F 'Scan 2 complete' >/dev/null
echo 'PASS: Rescan reports a new run even without Shizuku authorization.'
dump | grep -F 'No Shizuku manager installed · not connected' >/dev/null
tap 'Download Shizuku Next on GitHub'
if p=$(xy 'EdgeSwitch Test Browser');then a shell input tap $p;fi
waitxy 'Normal: https://github.com/rushiranpise/Shizuku-Next/releases/latest' >/dev/null
echo 'PASS: fresh installation shows Shizuku-first setup, and Download lands on the exact upstream GitHub release URL.'
a install -r --no-incremental build/shizuku-test.apk
a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so'
a shell input keyevent KEYCODE_BACK
scrolltap 'Rescan device features'
for _ in {1..14}; do
  if dump | grep -F 'Shizuku Next' | grep -F 'grant EdgeSwitch access' >/dev/null; then break; fi
  sleep .6
done
dump | grep -F 'Shizuku Next · grant EdgeSwitch access' >/dev/null
echo 'PASS: explicit rescan sees newly installed Shizuku Next and does not grant access automatically.' 
scrolltap 'Grant EdgeSwitch Shizuku access'
allowed=false
for _ in {1..22};do
 if xy 'Shizuku Next · connected to EdgeSwitch' >/dev/null;then allowed=true;break;fi
 for op in 'Allow' 'Allow all the time' 'Always allow' 'Allow only this time';do
    if pos=$(xy "$op");then a shell input tap $pos;break;fi
 done
 sleep .35
done
[[ "$allowed" == true ]]
scrolltap 'Continue to EdgeSwitch'
if [[ $from_guide == true ]]; then
 a shell input swipe 500 760 500 1860 380
 scrolltap 'Skip setup for now'
fi
waitxy 'Collapse all tabs' >/dev/null
tap 'Collapse all tabs'
waitxy 'Sidebar, collapsed' >/dev/null
tap 'Expand all tabs'
waitxy 'Sidebar, expanded' >/dev/null
seen=false
for _ in {1..15};do
 if xy 'Appearance, expanded' >/dev/null;then seen=true;break;fi
 scroll
done
[[ "$seen" == true ]]
echo 'PASS: Expand all opens multiple Settings tabs without closing Settings.'
# Configure native freeform on this disposable emulator only; the installed
# EdgeSwitch app itself does not write this Android development setting.
# With Shizuku active but unverified, the actual quick popup control is absent.
settings
tap 'Start EdgeSwitch'
waitxy 'Sidebar is on' >/dev/null
a shell input keyevent KEYCODE_HOME
open_from_handle
tap 'Show keyboard'
a shell input text Edge%sTest%sApp
waitxy 'Edge Test App' >/dev/null
absent 'Open Edge Test App in floating window'
waitxy 'Split screen with Edge Test App' >/dev/null
echo 'PASS: a supported phone exposes the row split shortcut before a launch is verified.'
if [[ ${SCAN_SPLIT_ONLY:-0} == 1 ]]; then
 a install -r --no-incremental build/emulator-split-fixture.apk
 tap 'Split screen with Edge Test App'
 tap 'Choose second app'
 a shell input text Edge%sPair%sApp
 tap 'Edge Pair App'
 found=false
 for _ in {1..18};do
  a shell dumpsys activity activities > diagnostics/split-proof.txt
  if grep -E 'Task\{.*za\.co\.edgeswitch\.testfixture.*mode=multi-window' diagnostics/split-proof.txt &&
     grep -E 'Task\{.*za\.co\.edgeswitch\.splitfixture.*mode=multi-window' diagnostics/split-proof.txt;then
    found=true
    break
  fi
  sleep .55
 done
 [[ "$found" == true ]]
 echo 'PASS: the restored sidebar split button opened both selected apps side by side.'
 a shell am force-stop za.co.edgeswitch.testfixture
 a shell am force-stop za.co.edgeswitch.splitfixture
 a shell input keyevent KEYCODE_HOME
 settings
 tap 'Search EdgeSwitch settings'
 a shell input text Rescan%sdevice%sfeatures
 tap 'Rescan device features'
 waitxy 'Set up EdgeSwitch' >/dev/null
 dump | grep -F 'Verified on this device' >/dev/null
 echo 'PASS: the device remains verified after rescan.'
 exit 0
fi
# Validate rendered pixels on the same icon before, during and after Android disables it.
javac -d "$out" tests/IconPixel.java
icon_pixel(){
 local kind=$1 label=$2 pos x y
 pos=$(waitxy "$label")
 read -r x y <<<"$pos"
 a exec-out screencap -p >"diagnostics/icon-$kind.png"
 java -cp "$out" IconPixel "diagnostics/icon-$kind.png" "$x" "$y" "$kind"
}
icon_pixel color 'App icon: Edge Test App'
a shell pm disable-user --user 0 za.co.edgeswitch.testfixture >/dev/null
icon_pixel grey 'Frozen icon: Edge Test App'
a shell pm enable --user 0 za.co.edgeswitch.testfixture >/dev/null
icon_pixel color 'App icon: Edge Test App'
echo 'PASS: enabled icon is green, frozen icon is grey, and enabling restores green without a manual refresh.'
tap Close
echo 'PASS: unsupported or unverified native popup is hidden while the app is still searchable.'
a shell settings put global enable_freeform_support 1
settings
tap 'Search EdgeSwitch settings'
a shell input text window%ssupport
tap 'Window support'
tap 'Test native pop-up'
tap 'Find an app to test'
a shell input text za.co.edgeswitch.testfixture
tap 'Edge Test App'
tap Test
found=false
for _ in {1..14};do
 a shell dumpsys activity activities > diagnostics/native-popup-tasks.txt
 if grep -E 'Task\{.*za\.co\.edgeswitch\.testfixture.*mode=freeform' diagnostics/native-popup-tasks.txt;then found=true;break;fi
 sleep .55
done
[[ "$found" == true ]] || { echo 'The selected fixture did not actually enter freeform mode.';exit 1; }
echo 'PASS: Shizuku opened the selected app as an actual native freeform pop-up; fullscreen was not accepted.'

a shell input keyevent KEYCODE_HOME
a shell am force-stop za.co.edgeswitch.testfixture
open_from_handle
tap 'Show keyboard'
a shell input text Edge%sTest%sApp
waitxy 'Edge Test App' >/dev/null
tap 'Open Edge Test App in floating window'
found=false
for _ in {1..14};do
 a shell dumpsys activity activities > diagnostics/native-popup-quick-tasks.txt
 if grep -E 'Task\{.*za\.co\.edgeswitch\.testfixture.*mode=freeform' diagnostics/native-popup-quick-tasks.txt;then found=true;break;fi
 sleep .55
done
[[ "$found" == true ]]
echo 'PASS: the actual EdgeSwitch pop-up icon opened a freeform window after compatibility verification.'
# Return from the popup and run the normal handle through repeated screen cycles.
a shell am force-stop za.co.edgeswitch.testfixture
handle_count(){
 a shell dumpsys window windows | grep -cE '^ *Window #[0-9]+ .*EdgeSwitch handle\}' || true
}
wait_handle_count(){
 for _ in {1..16};do
  if [[ $(handle_count) == "$1" ]];then return;fi
  sleep .5
 done
 echo "Expected $1 handle(s), found $(handle_count)" >&2;return 1
}
# Sleep on the normal, interactive launcher, not inside EdgeSwitch Settings.
a shell input keyevent KEYCODE_HOME
wait_handle_count 1
for _ in {1..3};do
 a shell input keyevent KEYCODE_SLEEP
 wait_handle_count 0
 a shell input keyevent KEYCODE_WAKEUP
 a shell wm dismiss-keyguard
 wait_handle_count 1
done
open_from_handle
waitxy 'Show keyboard' >/dev/null
tap Close
settings
tap 'Search EdgeSwitch settings'
a shell input text stop%sedgeswitch
a shell input keyevent KEYCODE_BACK
tap 'Stop EdgeSwitch'
a shell input keyevent KEYCODE_SLEEP
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
wait_handle_count 0
echo 'PASS: three screen-off cycles restore one usable handle; an explicit Stop is respected.'
tap 'Start EdgeSwitch'
wait_handle_count 1
a shell am force-stop za.co.edgeswitch.testfixture
a install -r --no-incremental build/emulator-split-fixture.apk
settings
tap 'Search EdgeSwitch settings'
a shell input text window%ssupport
tap 'Window support'
tap 'Test split screen'
tap 'Find an app to test'
a shell input text za.co.edgeswitch.testfixture
tap 'Edge Test App'
tap 'Find an app to test'
a shell input text za.co.edgeswitch.splitfixture
tap 'Edge Pair App'
tap Test
found=false
for _ in {1..14};do
 a shell dumpsys activity activities > diagnostics/split-proof.txt
 if grep -E 'Task\{.*za\.co\.edgeswitch\.testfixture.*mode=multi-window' diagnostics/split-proof.txt &&
    grep -E 'Task\{.*za\.co\.edgeswitch\.splitfixture.*mode=multi-window' diagnostics/split-proof.txt;then found=true;break;fi
 sleep .55
done
[[ "$found" == true ]]
settings
tap 'Search EdgeSwitch settings'
a shell input text window%ssupport
tap 'Window support'
dump | grep -F 'Verified on this device' >/dev/null
echo 'PASS: only an actual two-app split marks this device as verified.'
