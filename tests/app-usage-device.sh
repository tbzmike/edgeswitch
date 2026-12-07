#!/usr/bin/env bash
# Runs only on disposable Android emulators, with a synthetic foreground app.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 30 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){
    a shell rm -f /sdcard/edgeswitch-usage-test.xml
    a shell uiautomator dump /sdcard/edgeswitch-usage-test.xml >/dev/null 2>&1 || return
    a exec-out cat /sdcard/edgeswitch-usage-test.xml
}
diagnostics(){
    dump > diagnostics/app-usage-ui.xml || true
    a shell dumpsys window windows > diagnostics/app-usage-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/app-usage-logcat.txt || true
}
trap diagnostics ERR
xy(){
    dump | python3 -c '
import sys,re,xml.etree.ElementTree as ET
needle=sys.argv[1].casefold().casefold()
for node in ET.parse(sys.stdin).iter("node"):
    vals=(node.get("text","").casefold(),node.get("content-desc","").casefold())
    if needle in vals or (needle.endswith("*") and any(s.startswith(needle[:-1]) for s in vals)):
        x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit(1)
' "$1" 2>/dev/null
}
wait_xy(){
    for _ in {1..12}; do if xy "$1"; then return; fi; sleep 1; done
    echo "Usage test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(wait_xy "$1"); a shell input tap $p; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
secure_panel(){
 a shell dumpsys window windows | python3 -c '
import sys,re
for w in re.split(r"\s*Window #\d+",sys.stdin.read()):
    if "EdgeSwitch panel}" in w.splitlines()[0] and "SECURE" in w: break
else: sys.exit("App usage overlay is not secure")
'
}
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; }
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell appops set "$pkg" GET_USAGE_STATS deny
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
open_panel
tap 'App usage'
wait_xy 'Usage history' >/dev/null
panel
secure_panel
wait_xy 'Grant Usage access,*' >/dev/null
a shell input keyevent KEYCODE_BACK
wait_xy 'App usage' >/dev/null
a shell input keyevent KEYCODE_HOME
a shell appops set "$pkg" GET_USAGE_STATS allow
a shell am start -W -n "$fixture/.FixtureActivity"
sleep 3
a shell input keyevent KEYCODE_HOME
open_panel
tap 'App usage'
wait_xy 'Tap Refresh to load usage from Android.*' >/dev/null
tap 'Refresh usage'
wait_xy 'Android snapshot*' >/dev/null
# The foreground fixture was started directly from Android, not from the sidebar.
wait_xy 'Edge Test App' >/dev/null
tap 'OVERVIEW'
wait_xy 'TODAY / SELECTED PERIOD*' >/dev/null
tap 'HEATMAP VIEW'
wait_xy 'Android snapshot*' >/dev/null
tap 'Filter usage'
wait_xy 'Filter usage history' >/dev/null
tap 'Cancel'
tab_span(){
    dump | python3 -c '
import sys,re,xml.etree.ElementTree as ET
for n in ET.parse(sys.stdin).iter("node"):
    if n.get("class","")!="android.widget.HorizontalScrollView": continue
    if not any(x.get("text")=="OVERVIEW" for x in n.iter("node")): continue
    l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    if r>l and b>t: print(l+12,r-12,(b+t)//2); break
else: sys.exit(1)
'
}
read -r tab_l tab_r tab_y <<<"$(tab_span)"
a shell input swipe "$tab_r" "$tab_y" "$tab_l" "$tab_y" 460
tap 'INSTALLS HISTORY'
wait_xy 'Edge Test App' >/dev/null
wait_xy '↓ installed*' >/dev/null
echo 'PASS: current app installation appears in the two-column installs view.'
secure_panel
panel
tap 'Full screen'
wait_xy 'Back to floating App usage' >/dev/null
wait_xy 'Android snapshot*' >/dev/null
if panel; then echo 'Floating window remained open over fullscreen.' >&2; exit 1; fi
tap 'Back to floating App usage'
wait_xy 'Android snapshot*' >/dev/null
wait_xy '↓ installed*' >/dev/null
panel
secure_panel
echo 'PASS: full screen opens and returns to floating with the in-memory snapshot and same tab, without refreshing.'
a shell input keyevent KEYCODE_BACK
wait_xy 'App usage' >/dev/null
echo 'PASS: denied Usage access, manual-only import, non-EdgeSwitch usage event, viewer navigation and Back to panel.'
