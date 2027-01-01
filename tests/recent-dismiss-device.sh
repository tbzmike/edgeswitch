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
 a shell uiautomator dump /sdcard/swipe.xml >/dev/null &&
 a exec-out cat /sdcard/swipe.xml
}
trap 'dump >diagnostics/swipe.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/swipe-crash.txt || true; a shell dumpsys window windows >diagnostics/swipe-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class",""): continue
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
 a shell am start -W -n "$pkg/.MainActivity" >/dev/null
}
absent(){
 local label=$1
 if xy "$label" >/dev/null; then echo "Unexpected control: $label" >&2; return 1; fi
}
open_from_handle(){
 for _ in {1..8}; do if handle; then return; fi; sleep .4; done
 return 1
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
tap 'Start EdgeSwitch'
waitxy 'Sidebar is on' >/dev/null
app=$pkg
manager=moe.shizuku.privileged.api
[[ "$(adb shell id -u | tr -d '\r')" == 2000 ]]
adb install -r --no-incremental build/shizuku-test.apk
if ! adb shell 'p=$(pm path moe.shizuku.privileged.api); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-start.txt; then
  # Older official Shizuku exports start.sh from its home activity.
  adb shell monkey -p "$manager" -c android.intent.category.LAUNCHER 1 >/dev/null
  for _ in {1..20}; do
    adb shell test -r /sdcard/Android/data/moe.shizuku.privileged.api/start.sh && break
    sleep 1
  done
  adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh >> diagnostics/shizuku-start.txt
fi
settings
snapshot(){
  adb shell uiautomator dump /sdcard/shizuku-recent.xml >/dev/null
  adb exec-out cat /sdcard/shizuku-recent.xml > diagnostics/shizuku-ui.xml
}
center(){
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse("diagnostics/shizuku-ui.xml").iter("node"):
    if re.search(sys.argv[1], n.get("text",""), re.I):
        x,y,r,b=map(int,re.findall(r"\d+",n.attrib["bounds"]))
        print((x+r)//2,(y+b)//2)
        break
else: sys.exit(1)
PY
}
opened=false
for _ in {1..12}; do
  snapshot
  if pt=$(center '^Set up Live Recents with Shizuku$'); then
    read -r x y <<< "$pt"; adb shell input tap "$x" "$y"; opened=true; break
  fi
  adb shell input swipe 540 1850 540 1050 350
done
[[ "$opened" == true ]]
verified=false
for _ in {1..25}; do
  snapshot
  if grep -Fq 'Shizuku verified without root.' diagnostics/shizuku-ui.xml; then
    echo 'PASS: EdgeSwitch used ADB-started Shizuku to read live tasks; root was not granted.'
    verified=true
    break
  fi
  if pt=$(center '^(Allow|Allow all the time|Always allow|Allow only this time)$'); then
    read -r x y <<< "$pt"; adb shell input tap "$x" "$y"
  fi
  sleep 1
done
[[ "$verified" == true ]]
tap_text(){
  local pt x y
  for _ in {1..10}; do
    snapshot
    if pt=$(center "$1"); then
      read -r x y <<< "$pt"; adb shell input tap "$x" "$y"; return
    fi
    sleep .4
  done
  echo "Not found: $1" >&2; return 1
}
tap_text '^OK$'
a shell input keyevent KEYCODE_HOME
fixture=za.co.edgeswitch.testfixture
apk=$(a shell pm path "$pkg" | tr -d '\r' | sed -n 's/^package://p' | head -1)
launch(){
  open_from_handle
  tap 'All apps'
  waitxy 'All apps' >/dev/null
  tap 'Show keyboard'
  a shell input text Edge%sTest%sApp
  echo 'Selecting the app result, not the search input'
  tap 'Edge Test App'
}
check_focus(){
  a shell dumpsys activity activities | grep -E '(mResumedActivity|topResumedActivity)' | grep -F "$fixture"
}
test_swipe(){
  local direction=$1 y x1 x2
  launch
  for _ in {1..8}; do if check_focus; then break;fi;sleep .4;done
  check_focus
  a shell "CLASSPATH='$apk' app_process /system/bin za.co.edgeswitch.sidebar.BackgroundTaskDismiss 0 '$fixture'" | grep -F EDGE_CLOSE:0
  check_focus
  a shell input keyevent KEYCODE_HOME
  open_from_handle
  tap Recent
  waitxy 'Running in background' >/dev/null
  read -r _ y <<< "$(waitxy 'Edge Test App')"
  if [[ "$direction" == left ]];then x1=825; x2=280;else x1=270; x2=825;fi
  a shell input swipe "$x1" "$y" "$x2" "$y" 400
  for _ in {1..10};do
    if ! xy 'Running in background' >/dev/null;then break;fi
    sleep .4
  done
  absent 'Running in background'
  waitxy 'Edge Test App' >/dev/null
  a shell pm list packages -e --user 0 "$fixture" | tr -d '\r' | grep -Fx "package:$fixture"
  a shell dumpsys activity activities > "diagnostics/tasks-after-$direction.txt"
  ! grep -E 'ActivityRecord\{.*za\.co\.edgeswitch\.testfixture/' "diagnostics/tasks-after-$direction.txt"
  tap Close
  echo "PASS: Shizuku $direction swipe closes the background task, retains history and leaves app enabled; focused app is protected."
}
test_swipe left
test_swipe right

a shell input keyevent KEYCODE_HOME
fixture=za.co.edgeswitch.testfixture
apk=$(a shell pm path "$pkg" | tr -d '\r' | sed -n 's/^package://p' | head -1)
launch(){
  open_from_handle
  tap 'All apps'
  waitxy 'All apps' >/dev/null
  tap 'Show keyboard'
  a shell input text Edge%sTest%sApp
  tap 'Edge Test App'
}
check_focus(){
  a shell dumpsys activity activities | grep -E '(mResumedActivity|topResumedActivity)' | grep -F "$fixture"
}
test_swipe(){
  local direction=$1 y x1 x2
  launch
  for _ in {1..8}; do if check_focus; then break;fi;sleep .4;done
  check_focus
  a shell "CLASSPATH='$apk' app_process /system/bin za.co.edgeswitch.sidebar.BackgroundTaskDismiss 0 '$fixture'" | grep -F EDGE_CLOSE:0
  check_focus
  a shell input keyevent KEYCODE_HOME
  open_from_handle
  tap Recent
  waitxy 'Running in background' >/dev/null
  read -r _ y <<< "$(waitxy 'Edge Test App')"
  if [[ "$direction" == left ]];then x1=825; x2=280;else x1=270; x2=825;fi
  a shell input swipe "$x1" "$y" "$x2" "$y" 400
  for _ in {1..10};do
    if ! xy 'Running in background' >/dev/null;then break;fi
    sleep .4
  done
  absent 'Running in background'
  waitxy 'Edge Test App' >/dev/null
  a shell pm list packages -e --user 0 "$fixture" | tr -d '\r' | grep -Fx "package:$fixture"
  a shell dumpsys activity activities > "diagnostics/tasks-after-$direction.txt"
  ! grep -E 'ActivityRecord\{.*za\.co\.edgeswitch\.testfixture/' "diagnostics/tasks-after-$direction.txt"
  tap Close
  echo "PASS: Shizuku $direction swipe closes the background task, retains history and leaves app enabled; focused app is protected."
}
test_swipe left
test_swipe right
