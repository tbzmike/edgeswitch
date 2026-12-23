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
scrolltap 'Compact panel'
settings
scrolltap 'Search history'
tap 'Keep phone search history'
tap 'Keep web search history'
dump | python3 -c '
import sys, xml.etree.ElementTree as E
items={n.get("text"):n.get("checked") for n in E.parse(sys.stdin).iter("node") if n.get("checkable")=="true"}
assert items.get("Keep phone search history")=="true" and items.get("Keep web search history")=="true", items
'
tap Done
panelquery(){
    open_from_handle
    waitxy Recents >/dev/null
    tap 'Show keyboard'
    waitxy 'Hide keyboard' >/dev/null
    tap 'Search phone'
    a shell input text "$1"
}
panelquery zzarchtypedonly
tap Close
panelquery zzarchtyped
waitxy 'No matches.' >/dev/null
absent zzarchtypedonly
tap Close
panelquery zzarchphonequery
waitxy 'No matches.' >/dev/null
a shell input keyevent KEYCODE_ENTER
sleep 1
tap Close
panelquery zzarchphone
waitxy zzarchphonequery >/dev/null
waitxy 'Phone search' >/dev/null
tap Close
echo 'PASS: phone queries are saved on submit, not while typing.'
settings
scrolltap 'Web search'
tap 'Offer web search when there are no local matches'
tap Done
panelquery zzarchwebquery
tap 'Search Google'
waitxy 'Open web search in browser' >/dev/null
tap 'Set as default search browser'
tap 'EdgeSwitch Test Browser'
waitxy 'Private: https://www.google.com/search?q=zzarchwebquery' >/dev/null
a shell input keyevent KEYCODE_HOME
settings
open_from_handle
waitxy Recents >/dev/null
absent zzarchwebquery
tap Close
panelquery zzarchweb
waitxy zzarchwebquery >/dev/null
waitxy 'Google search' >/dev/null
tap zzarchwebquery
waitxy 'Private: https://www.google.com/search?q=zzarchwebquery' >/dev/null
echo 'PASS: an opted-in web query is searchable even with Web Recents off.'
a shell input keyevent KEYCODE_HOME
settings
scrolltap 'Search history'
tap 'Keep phone search history'
tap Done
panelquery zzarchphone
waitxy 'Search Google' >/dev/null
absent zzarchphonequery
tap Close
settings
scrolltap 'Search history'
tap 'Clear search history'
waitxy 'Clear both search histories?' >/dev/null
tap Clear
waitxy 'Search history cleared.' >/dev/null
tap Done
panelquery zzarchweb
waitxy 'Search Google' >/dev/null
absent zzarchwebquery
echo 'PASS: disabling phone history hides it, and clearing removes stored web history.'
