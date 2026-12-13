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
 a shell uiautomator dump /sdcard/live-archive.xml >/dev/null &&
 a exec-out cat /sdcard/live-archive.xml
}
trap 'dump >diagnostics/live-archive.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/live-archive-crash.txt || true; a shell dumpsys window windows >diagnostics/live-archive-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1]!="Search EdgeSwitch settings": continue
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
 a shell input keyevent KEYCODE_HOME
 a shell am start -W -f 0x10008000 -n "$pkg/.MainActivity"
}
contains(){
  for _ in {1..12}; do
    dump > diagnostics/live-archive.xml || true
    if grep -F "$1" diagnostics/live-archive.xml >/dev/null;then return;fi
    sleep .4
  done
  echo "Notification archive did not show: $1" >&2;return 1
}
absent(){
  dump > diagnostics/live-archive.xml
  if grep -F "$1" diagnostics/live-archive.xml >/dev/null;then echo "Unexpected archived row: $1" >&2;return 1;fi
}
find_setting(){
  settings
  if q=$(xy 'Clear settings search');then a shell input tap $q;fi
  tap 'Search EdgeSwitch settings'
  a shell input text "$1"
  tap "$2"
}
[[ "$(a shell id -u | tr -d '\r')" == 2000 ]]
a install --no-incremental -r "$2"
a shell pm clear "$pkg"
a install --no-incremental -r "$1"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
a shell cmd notification post -t preconsent_fixture_title preconsent_fixture_tag preconsent_fixture_body
find_setting live%snotification%scapture 'Live notification capture'
waitxy 'Live capture is off.' >/dev/null
tap 'Turn on live capture'
tap Continue
# Emulator-only user permission step. The preceding UI action must enable the listener first.
a shell cmd notification allow_listener "$pkg/.LiveNotificationArchive" 0
find_setting live%snotification%scapture 'Live notification capture'
contains 'Live capture is on.'
a shell cmd notification post -t live_fixture_title live_fixture_tag live_fixture_body
sleep 2
a shell cmd notification post -t live_fixture_title live_fixture_tag live_fixture_body
find_setting notification%simport 'Notification import & archive'
contains live_fixture_title
absent preconsent_fixture_title
python3 - <<'CHECK'
import xml.etree.ElementTree as E
n=list(E.parse("diagnostics/live-archive.xml").iter("node"))
assert sum(x.get("text")=="live_fixture_title" for x in n)==1
CHECK
echo 'PASS: Android notification listener records new posts only, ignores unchanged callbacks, and runs under a non-root test.'
a shell input keyevent KEYCODE_BACK
find_setting live%snotification%scapture 'Live notification capture'
tap 'Turn off live capture'
contains 'Live capture is off.'
a shell cmd notification post -t afteroff_fixture_title afteroff_fixture_tag afteroff_fixture_body
a shell input keyevent KEYCODE_BACK
find_setting notification%simport 'Notification import & archive'
contains live_fixture_title
absent afteroff_fixture_title
echo 'PASS: turning live capture off stops saving and preserves previous archive rows.'
