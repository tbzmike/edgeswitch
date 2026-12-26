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
    a shell dumpsys activity uri-permissions > diagnostics/files-uri-after-launch.txt || true
    a shell logcat -d -s ActivityTaskManager:V UriGrantsManagerService:V PackageManager:V > diagnostics/files-handoff.txt || true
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
a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE deny
a shell pm disable-user --user 0 "$handler"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
open_panel
tap 'Choose folder'
fixture_picker_ready(){
  dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
nodes=list(E.parse(sys.stdin).iter("node"))
if any(n.get("text","").casefold()=="open from" for n in nodes):sys.exit(1)
if not any(n.get("text","")=="Clips" for n in nodes):sys.exit(1)
for n in nodes:
 if n.get("text","").casefold()=="use this folder" and n.get("enabled")=="true":
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>x and b>y: print((x+r)//2,(y+b)//2);break
else:sys.exit(1)
' 2>/dev/null
}
chosen=''
for _ in {1..12}; do
    if chosen=$(fixture_picker_ready); then break; fi
    if p=$(xy 'EdgeSwitch QA files'); then a shell input tap $p
    elif p=$(xy 'Show roots|Open navigation drawer|Show navigation drawer'); then a shell input tap $p; fi
    sleep .6
done
[[ -n "$chosen" ]]
a shell input tap $chosen
confirmed=0
for _ in {1..10}; do
    if p=$(xy Allow); then a shell input tap $p; confirmed=1; break; fi
    if p=$(fixture_picker_ready); then a shell input tap $p; fi
    sleep .6
done
[[ "$confirmed" == 1 ]]
waitxy 'Alpha.md' >/dev/null
a shell dumpsys uri_grants > diagnostics/files-uri-grants.txt || true
panel
# Recents is current storage metadata, not merely opening history. The fixture has never been opened.
tap Recents
waitxy '5 recent items' >/dev/null
dump | python3 -c '
import sys,xml.etree.ElementTree as ET
names=[n.get("text") for n in ET.parse(sys.stdin).iter("node")]
assert names.index("Audio.mp3")<names.index("Subnote.md")<names.index("Zeta.txt")<names.index("Alpha.md")<names.index("▸  Clips"),names
'
tap '▸  Clips'
waitxy 'Subnote.md' >/dev/null
tap Up
waitxy 'Alpha.md' >/dev/null
echo 'PASS: fresh SAF files and exact nested folder appear by real modified timestamps before any file is opened.'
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
tap Search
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
dump | python3 -c '
import sys,xml.etree.ElementTree as ET
texts=[n.get("text","") for n in ET.parse(sys.stdin).iter("node")]
assert any("READ_ONLY_OK" in t and "# Nested QA note" in t and "Read-only preview marker" in t for t in texts),texts
'
echo 'PASS: disabled compatible reader appears; manual enable resumes EdgeSwitch and opens the same file read-only.'
a shell input keyevent KEYCODE_HOME
open_panel
tap 'Alpha.md'
waitxy 'READ_ONLY_OK*' >/dev/null
dump | python3 -c '
import sys,xml.etree.ElementTree as ET
texts=[n.get("text","") for n in ET.parse(sys.stdin).iter("node")]
assert any("READ_ONLY_OK" in t and "# Alpha QA note" in t for t in texts),texts
'
a shell input keyevent KEYCODE_HOME
open_panel
tap Defaults
tap 'Clear all defaults'
tap 'Alpha.md'
waitxy 'Alpha QA note*' >/dev/null
panel
echo 'PASS: full-screen round-trip preserves preview; compatible default remembered and cleared.'

# Open the same preview in a real independent overlay, not another sidebar mode.
tap 'Floating window'
waitxy 'Close floating Files' >/dev/null
waitxy 'Alpha QA note*' >/dev/null
floating(){ a shell dumpsys window windows | grep -F 'EdgeSwitch floating Files}' >/dev/null; }
floating
panel_gone=0
for _ in {1..12}; do
    windows=$(a shell dumpsys window windows)
    if ! grep -Fq 'EdgeSwitch panel}' <<< "$windows"; then panel_gone=1; break; fi
    sleep .4
done
[[ "$panel_gone" == 1 ]] || { echo 'Files window left the original sidebar attached' >&2; false; }
# Use actual touch entry points and compare the accessibility bounds, which
# reflect the live WindowManager frame without depending on device density.
read -r mx my <<< "$(waitxy 'Move floating Files window')"
a shell input swipe "$mx" "$my" "$mx" "$((my+20))" 500
read -r mx2 my2 <<< "$(waitxy 'Move floating Files window')"
[[ "$my2" -gt "$my" ]]
read -r rx ry <<< "$(waitxy 'Resize floating Files window')"
a shell input swipe "$rx" "$ry" "$((rx-70))" "$((ry-60))" 500
read -r rx2 ry2 <<< "$(waitxy 'Resize floating Files window')"
[[ "$rx2" -lt "$rx" && "$ry2" -lt "$ry" ]]
floating
tap 'Full screen Files'
waitxy 'Back to floating Files' >/dev/null
waitxy 'Alpha QA note*' >/dev/null
tap 'Back to floating Files'
waitxy 'Close floating Files' >/dev/null
waitxy 'Alpha QA note*' >/dev/null
floating
tap 'Back to files'
tap Recents
waitxy '5 recent items' >/dev/null
tap 'Opened history'
waitxy '2 opened files' >/dev/null
dump | python3 -c '
import sys,xml.etree.ElementTree as ET
names=[n.get("text") for n in ET.parse(sys.stdin).iter("node")]
assert names.count("Alpha.md")==1 and names.count("Subnote.md")==1,names
assert names.index("Alpha.md")<names.index("Subnote.md"),names
'
tap 'Subnote.md'
waitxy 'Nested QA note*' >/dev/null
tap 'Back to recents'
tap 'Close floating Files'
gone=0
for _ in {1..12}; do
    windows=$(a shell dumpsys window windows)
    if ! grep -Fq 'EdgeSwitch floating Files}' <<< "$windows"; then gone=1; break; fi
    sleep .4
done
[[ "$gone" == 1 ]] || { echo 'Floating Files did not close' >&2; false; }
echo 'PASS: independent secure floating Files window moved and resized, preserved preview through full screen, and reopened exact recent document.'
# Recents persists without a service running or indexing the phone.
a shell am force-stop "$pkg"
open_panel
tap Recents
waitxy '5 recent items' >/dev/null
tap 'Opened history'
waitxy '2 opened files' >/dev/null
dump | python3 -c '
import sys,xml.etree.ElementTree as ET
names=[n.get("text") for n in ET.parse(sys.stdin).iter("node")]
assert names.index("Subnote.md")<names.index("Alpha.md"),names
'
tap Defaults
tap 'Forget chosen folder'
tap Recents
waitxy 'Allow storage access or choose a folder to see recent files.' >/dev/null
if xy 'Subnote.md';then echo 'Revoked recent file remains visible' >&2;false;fi
tap 'Opened history'
waitxy 'No opened files*' >/dev/null
tap 'Clear history'
tap 'Clear recent history'
waitxy 'No opened files*' >/dev/null
echo 'PASS: opened history remains deduplicated, persisted newest-first, hidden when the grant is revoked, and clearable.'

# Existing shared-storage opt-in, explicitly granted only to the disposable emulator.
a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE allow
a shell mkdir -p /sdcard/Download /sdcard/Documents
a shell 'printf "Existing file" > /sdcard/Download/EdgeSwitchQALatestOlder.txt'
sleep 2
a shell 'printf "# New QA document" > /sdcard/Documents/EdgeSwitchQALatestNew.md'
sleep 2
a shell mkdir -p /sdcard/Download/EdgeSwitchQALatestFolder
a shell 'printf "Inside the new folder" > /sdcard/Download/EdgeSwitchQALatestFolder/EdgeSwitchQANewInside.txt'
a shell am force-stop "$pkg"
open_panel
tap Recents
waitxy '▸  EdgeSwitchQALatestFolder' >/dev/null
waitxy 'EdgeSwitchQALatestNew.md' >/dev/null
tap '▸  EdgeSwitchQALatestFolder'
waitxy 'EdgeSwitchQANewInside.txt' >/dev/null
tap 'EdgeSwitchQANewInside.txt'
waitxy 'Inside the new folder*' >/dev/null
tap 'Back to files'
tap Recents
tap 'Opened history'
waitxy 'EdgeSwitchQANewInside.txt' >/dev/null
tap 'Clear history'
tap 'Clear recent history'
waitxy 'No opened files*' >/dev/null
a shell test -f /sdcard/Download/EdgeSwitchQALatestFolder/EdgeSwitchQANewInside.txt
a shell test -f /sdcard/Documents/EdgeSwitchQALatestNew.md
tap 'Latest files & folders'
waitxy '▸  EdgeSwitchQALatestFolder' >/dev/null
waitxy 'EdgeSwitchQALatestNew.md' >/dev/null
echo 'PASS: newly created shared storage folders and files appear without opening, exact nested file opens, clearing history leaves real files and latest entries intact.'
