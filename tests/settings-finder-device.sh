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
 a shell uiautomator dump /sdcard/settings-finder.xml >/dev/null &&
 a exec-out cat /sdcard/settings-finder.xml
}
trap 'dump >diagnostics/settings-finder.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/settings-finder-crash.txt || true; a shell dumpsys window windows >diagnostics/settings-finder-windows.txt || true' ERR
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
 a shell am start -W -n "$pkg/.MainActivity" >/dev/null
}
absent(){
 if xy "$1" >/dev/null; then echo "Unexpected open settings row: $1" >&2; return 1; fi
}
query(){
 tap "Search EdgeSwitch settings"
 a shell input text "$1"
}
clear(){
 tap 'Clear settings search'
 waitxy "Search EdgeSwitch settings" >/dev/null
}
a install --no-incremental -r "$2"
a shell pm clear "$pkg"
a install --no-incremental -r "$1"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
waitxy "Start EdgeSwitch" >/dev/null
waitxy "Sidebar, expanded" >/dev/null
absent "Appearance · themes, colors & styles"
tap "Appearance"
waitxy "Appearance, expanded" >/dev/null
waitxy "Appearance · themes, colors & styles" >/dev/null
tap "Appearance, expanded"
waitxy "Appearance, collapsed" >/dev/null
absent "Appearance · themes, colors & styles"
echo 'PASS: settings tabs open and collapse, and the sidebar start control stays visible.'
query clear%sgarbage
waitxy "No matching EdgeSwitch settings." >/dev/null
clear
query online%ssuggestions
tap "Online suggestions while typing"
waitxy "Offer web search when there are no local matches" >/dev/null
waitxy "Online suggestions while typing" >/dev/null
tap Done
waitxy "Online suggestions while typing" >/dev/null
clear
query restore%sfrom%sbackup
tap "Restore from backup"
waitxy "Create backup" >/dev/null
waitxy "Restore from backup" >/dev/null
a shell input keyevent KEYCODE_BACK
waitxy "Restore from backup" >/dev/null
clear
query compact%spanel
tap "Compact panel"
waitxy "Sidebar, expanded" >/dev/null
waitxy "Compact panel" >/dev/null
dump > diagnostics/settings-tested.xml
python3 - <<'CHECK'
import xml.etree.ElementTree as E
row=next(n for n in E.parse("diagnostics/settings-tested.xml").iter("node")
         if n.get("text")=="Compact panel" and n.get("checkable")=="true")
assert row.get("checked")=="false",row.attrib
CHECK
echo 'PASS: global results open controls in different subpages, preserve the query on return, and never toggle a setting just by selecting a result.'
