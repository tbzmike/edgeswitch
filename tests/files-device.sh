#!/usr/bin/env bash
# Disposable emulator only. Uses a synthetic SAF provider and handler, not user files.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
handler=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /sdcard/edgeswitch-files-test.xml; a shell uiautomator dump /sdcard/edgeswitch-files-test.xml >/dev/null 2>&1 || return; a exec-out cat /sdcard/edgeswitch-files-test.xml; }
diag(){
    dump > diagnostics/files-ui.xml || true
    a shell dumpsys window windows > diagnostics/files-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/files-crashes.txt || true
}
trap diag ERR
xy(){
  dump | python3 -c '
import re, sys, xml.etree.ElementTree as ET
need=sys.argv[1].casefold().split("|")
for n in ET.parse(sys.stdin).iter("node"):
    vals=[n.get(k,"").casefold() for k in ("text","content-desc")]
    if any(any(v.startswith(p[:-1]) if p.endswith("*") else v==p for v in vals) for p in need):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y: print((x+r)//2,(y+b)//2); break
else: sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){
  for _ in {1..12}; do if xy "$1"; then return; fi; sleep .6; done
  echo "Files test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(waitxy "$1"); a shell input tap $p; }
tap_result(){
    local xypos path
    for _ in {1..6}; do
        if xypos=$(xy "$1"); then a shell input tap $xypos; return; fi
        path=$(dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
    if n.get("class")=="android.widget.ScrollView" and n.get("scrollable")=="true":
        x,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        print((x+r)//2,t+(b-t)*4//5,(x+r)//2,t+(b-t)//4)
        break
else: sys.exit(1)
')
        a shell input swipe $path 400
    done
    echo "No picker result: $1" >&2; return 1
}
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; waitxy "Pinned|All apps|Files" >/dev/null; for _ in {1..4}; do if xy Files >/dev/null; then tap Files; panel; return; fi; scroll_sidebar_tabs forward; done; return 1; }
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a install -r --no-incremental "$3"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell pm disable-user --user 0 "$handler"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
open_panel
tap 'Choose folder'
if ! xy 'EdgeSwitch QA files' >/dev/null; then
  tap 'Show roots|Open navigation drawer|Show navigation drawer'
fi
tap 'EdgeSwitch QA files'
tap 'Use this folder'
tap 'Allow'
waitxy 'Alpha.md' >/dev/null
panel
tap 'Type: All'
tap 'Audio'
waitxy 'Audio.mp3' >/dev/null
tap 'Type: Audio'
tap 'All'
tap 'Sort: Name'
tap 'Size'
tap 'Ascending; switch to descending'
dump | python3 -c '
import sys, xml.etree.ElementTree as ET
texts=[n.get("text") for n in ET.parse(sys.stdin).iter("node")]
assert texts.index("Audio.mp3") < texts.index("Zeta.txt") < texts.index("Alpha.md"), texts
'
tap 'Search files and folders'
a shell input text 'Subnote'
a shell input keyevent KEYCODE_ENTER
tap 'Subnote.md'
waitxy 'Nested QA note*' >/dev/null
panel
echo 'PASS: read-only tree selection, media-type filtering, descending size sort, recursive search and in-panel Markdown preview.'
tap 'Full screen'
waitxy 'Back to floating Files' >/dev/null
waitxy 'Nested QA note*' >/dev/null
tap 'Back to floating Files'
waitxy 'Nested QA note*' >/dev/null
panel
tap 'Open with'
tap 'Remember for this type'
tap_result 'Fixture Text Reader, frozen'
tap 'Enable and open file'
tap 'Enable manually in Android Settings'
a shell pm enable --user 0 "$handler"
a shell input keyevent KEYCODE_BACK
waitxy 'READ_ONLY_OK*' >/dev/null
echo 'PASS: disabled compatible reader appears; manual enable resumes EdgeSwitch and opens the same file read-only.'
a shell input keyevent KEYCODE_HOME
open_panel
tap 'Alpha.md'
waitxy 'READ_ONLY_OK*' >/dev/null
a shell input keyevent KEYCODE_HOME
open_panel
tap Defaults
tap 'Clear all defaults'
tap 'Alpha.md'
waitxy 'Alpha QA note*' >/dev/null
panel
echo 'PASS: full-screen round-trip preserves preview; compatible default remembered and cleared.'
