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
 a shell uiautomator dump /sdcard/compact.xml >/dev/null &&
 a exec-out cat /sdcard/compact.xml
}
trap 'dump >diagnostics/compact.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/compact-crash.txt || true; a shell dumpsys window windows >diagnostics/compact-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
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
a install --no-incremental -r build/web-recents-fixture.apk
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
tap 'Start EdgeSwitch'
waitxy 'Sidebar is on' >/dev/null
scrolltap 'Supported links'
for _ in {1..10};do if dump | grep -F 'Updated ' >/dev/null;then break;fi;sleep .4;done
dump | grep -F 'Updated ' >/dev/null
a install --no-incremental -r build/emulator-file-handler.apk
a shell pm disable-user --user 0 za.co.edgeswitch.filehandler
# Enter the host into the scoped filter while the previous snapshot is still open.
tap 'Search apps or domains'
a shell input text www.jw.org
absent 'Fixture Text Reader · Frozen'
tap 'Refresh supported links'
waitxy 'Fixture Text Reader · Frozen' >/dev/null
tap 'Fixture Text Reader · Frozen'
dump | grep -F 'https://www.jw.org' >/dev/null
tap Done
tap '‹ Back'
echo 'PASS: refresh discovers a newly installed frozen app and shows its declared domain.'
settings
scrolltap 'Web and email link routing'
tap 'Offer EdgeSwitch for web links'
tap Done
a shell cmd role add-role-holder --user 0 android.app.role.BROWSER "$pkg" 0
a shell "am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d 'https://www.jw.org/finder?docid=12'"
waitxy 'Fixture JW Library · Frozen' >/dev/null
tap Cancel
echo 'PASS: the indexed frozen app is still validated by Android’s exact URL resolver.'
a shell pm uninstall za.co.edgeswitch.filehandler
settings
open_from_handle
tap 'Refresh EdgeSwitch data'
sleep 3
tap Close
settings
scrolltap 'Supported links'
tap 'Search apps or domains'
a shell input text www.jw.org
absent 'Fixture Text Reader'
tap '‹ Back'
echo 'PASS: panel Refresh removes an uninstalled app from the cached list.'
settings
scrolltap 'Compact panel'
settings
scrolltap 'Web search'
tap 'Offer web search when there are no local matches'
scrolltap 'Save web searches in Recents'
tap Done
query(){
   open_from_handle
   waitxy Recents >/dev/null
   tap 'Show keyboard'
   waitxy 'Hide keyboard' >/dev/null
   tap 'Search phone'
   a shell input text "$1"
}
first=zzarrowquerya
query "$first"
tap 'Search Google'
tap 'Set as default search browser'
tap 'EdgeSwitch Test Browser'
waitxy "Private: https://www.google.com/search?q=$first" >/dev/null
a shell input keyevent KEYCODE_HOME
settings
query zzarrowque
waitxy "$first" >/dev/null
tap "Edit saved web search: $first"
waitxy 'Hide keyboard' >/dev/null
dump | python3 -c '
import sys,xml.etree.ElementTree as E
assert any(x.get("class")=="android.widget.EditText" and x.get("text")==sys.argv[1] for x in E.parse(sys.stdin).iter("node"))
' "$first"
absent "Private: https://www.google.com/search?q=$first"
a shell input text extra
tap 'Search Google'
waitxy "Private: https://www.google.com/search?q=${first}extra" >/dev/null
echo 'PASS: arrow prefills the exact saved query without opening the browser, then the edited query can be submitted.'
