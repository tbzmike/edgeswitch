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
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell appops set "$pkg" GET_USAGE_STATS allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
tap 'Start EdgeSwitch'
waitxy 'Sidebar is on' >/dev/null
open_from_handle
tap 'Refresh EdgeSwitch data'
waitxy 'Refresh EdgeSwitch data' >/dev/null
tap Close
settings
scrolltap 'Compact panel'
open_from_handle
waitxy Recents >/dev/null
tap 'Show keyboard'
waitxy 'Hide keyboard' >/dev/null
a shell input text settings
waitxy 'Search results' >/dev/null
dump > diagnostics/recents-search.xml
tap 'Android Settings'
for _ in {1..10}; do
    top=$(a shell dumpsys activity activities)
    if grep -E 'topResumedActivity=.*com.android.settings/' <<<"$top" >/dev/null; then break; fi
    sleep .4
done
grep -E 'topResumedActivity=.*com.android.settings/' <<<"$top" >/dev/null
printf '%s\n' "$top" > diagnostics/recents-launched.txt
sleep 5
a shell input keyevent KEYCODE_HOME
sleep 1
settings
open_from_handle
waitxy Recents >/dev/null
waitxy 'Android Settings' >/dev/null
for _ in {1..6}; do
    if grep -qE 'content-desc="Last foreground session: [0-9]+ s"' <<<"$(dump)"; then
        a exec-out screencap -p > diagnostics/recents-duration.png
        break
    fi
    sleep .5
done
grep -qE 'content-desc="Last foreground session: [0-9]+ s"' <<<"$(dump)"
tap Close
a shell appops set "$pkg" GET_USAGE_STATS ignore
settings
open_from_handle
waitxy 'Android Settings' >/dev/null
if grep -q 'Last foreground session:' <<<"$(dump)"; then echo 'Duration exposed without Usage Access'; exit 1; fi
waitxy 'Allow usage access for durations' >/dev/null
tap Close
settings
scrolltap 'Web search'
waitxy 'Offer web search when there are no local matches' >/dev/null
tap 'Offer web search when there are no local matches'
tap 'Search engine: Google'
tap Bing
waitxy 'Search engine: Bing' >/dev/null
waitxy 'Online suggestions while typing' >/dev/null
waitxy 'Use browser account sessions' >/dev/null
tap Done
open_from_handle
waitxy Recents >/dev/null
tap 'Show keyboard'
waitxy 'Hide keyboard' >/dev/null
a shell input text settings
waitxy 'Android Settings' >/dev/null
absent 'Search Bing'
tap 'Clear search'
a shell input text zzqxxjvvq6892
waitxy 'Search Bing' >/dev/null
a exec-out screencap -p > diagnostics/web-fallback.png
tap 'Clear search'
absent 'Search Bing'
echo 'PASS: signed upgrade, observed Settings duration, direct Usage Access prompt, selectable web engine, and local-first web fallback.'

