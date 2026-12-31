#!/usr/bin/env bash
# Disposable emulator only. Uses a synthetic SAF provider and handler, not user files.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/files-list-navigation.sh
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
handler=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /data/local/tmp/edgeswitch-files-test.xml; a shell uiautomator dump /data/local/tmp/edgeswitch-files-test.xml >/dev/null 2>&1 || return; a exec-out cat /data/local/tmp/edgeswitch-files-test.xml; }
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
open_panel(){ open_files_panel; }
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
if not any(n.get("text","")==sys.argv[1] for n in nodes):sys.exit(1)
for n in nodes:
 if n.get("text","").casefold()=="use this folder" and n.get("enabled")=="true":
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>x and b>y: print((x+r)//2,(y+b)//2);break
else:sys.exit(1)
' "${1:-Clips}" 2>/dev/null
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
file_row_xy 'Alpha.md' >/dev/null
a shell dumpsys uri_grants > diagnostics/files-uri-grants.txt || true
panel
# Recents is current storage metadata, not merely opening history. The fixture has never been opened.
tap Recents
waitxy '5 recent items' >/dev/null
file_order Audio.mp3 Subnote.md Zeta.txt Alpha.md '▸  Clips'
file_row_tap '▸  Clips'
file_row_xy 'Subnote.md' >/dev/null
tap Up
file_row_xy 'Alpha.md' >/dev/null
echo 'PASS: fresh SAF files and exact nested folder appear by real modified timestamps before any file is opened.'
tap 'Files options'
tap 'Type: All'
tap 'Audio'
file_row_xy 'Audio.mp3' >/dev/null
tap 'Files options'
tap 'Type: Audio'
tap 'All'
tap 'Files options'
tap 'Sort: Name'
tap 'Size'
tap 'Files options'
tap 'Ascending; switch to descending'
file_order Audio.mp3 Zeta.txt Alpha.md
tap 'Search files'
tap 'Search files and folders'
a shell input text 'Subnote'
tap Search
file_row_tap 'Subnote.md'
waitxy 'Nested QA note*' >/dev/null
panel
echo 'PASS: read-only tree selection, media-type filtering, descending size sort, recursive search and in-panel Markdown preview.'
tap 'Files options'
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
file_row_tap 'Alpha.md'
waitxy 'READ_ONLY_OK*' >/dev/null
dump | python3 -c '
import sys,xml.etree.ElementTree as ET
texts=[n.get("text","") for n in ET.parse(sys.stdin).iter("node")]
assert any("READ_ONLY_OK" in t and "# Alpha QA note" in t for t in texts),texts
'
a shell input keyevent KEYCODE_HOME
open_panel
tap 'Files options'
tap Defaults
tap 'Clear all defaults'
file_row_tap 'Alpha.md'
waitxy 'Alpha QA note*' >/dev/null
panel
echo 'PASS: full-screen round-trip preserves preview; compatible default remembered and cleared.'

# Open the same preview in a real independent overlay, not another sidebar mode.
tap 'Files options'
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
file_order Alpha.md Subnote.md
file_row_tap 'Subnote.md'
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
file_order Subnote.md Alpha.md
tap 'Files options'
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
file_row_xy '▸  EdgeSwitchQALatestFolder' >/dev/null
# Confirm the actual visible row's lazily populated count and storage path.
folder_meta=0
for _ in {1..6}; do
    if dump | python3 -c '
import sys,xml.etree.ElementTree as E
root=E.parse(sys.stdin); parents={child:parent for parent in root.iter() for child in parent}
for node in root.iter("node"):
    if node.get("text")!="▸  EdgeSwitchQALatestFolder":continue
    for label in parents[node]:
        v=label.get("text","")
        if v.startswith("1 item · ") and v.endswith("Internal storage / Download"): sys.exit(0)
sys.exit(1)
';then folder_meta=1;break;fi
    sleep .35
done
[[ "$folder_meta" == 1 ]] || { echo "Newest folder metadata/count was not visible" >&2; false; }
# The folder was created after the newer document and older file, so its
# actual row must come first. The nested file can tie the folder's timestamp.
file_order '▸  EdgeSwitchQALatestFolder' EdgeSwitchQALatestNew.md EdgeSwitchQALatestOlder.txt
file_row_tap '▸  EdgeSwitchQALatestFolder'
file_row_xy 'EdgeSwitchQANewInside.txt' >/dev/null
file_row_tap 'EdgeSwitchQANewInside.txt'
waitxy 'Inside the new folder*' >/dev/null
tap 'Back to files'
tap Recents
tap 'Opened history'
file_row_xy 'EdgeSwitchQANewInside.txt' >/dev/null
tap 'Clear history'
tap 'Clear recent history'
waitxy 'No opened files*' >/dev/null
a shell test -f /sdcard/Download/EdgeSwitchQALatestFolder/EdgeSwitchQANewInside.txt
a shell test -f /sdcard/Documents/EdgeSwitchQALatestNew.md
tap 'Latest files & folders'
file_row_xy '▸  EdgeSwitchQALatestFolder' >/dev/null
file_row_xy 'EdgeSwitchQALatestNew.md' >/dev/null
echo 'PASS: newly created shared storage folders and files appear without opening, exact nested file opens, clearing history leaves real files and latest entries intact.'
# Real visible-row decorations from the existing authorized shared storage.
decor=$(mktemp -d)
trap 'rm -rf "$decor"' EXIT
python3 - "$decor" <<'DECOR'
import pathlib,struct,sys,zlib
root=pathlib.Path(sys.argv[1])
def chunk(tag,data):
    return struct.pack(">I",len(data))+tag+data+struct.pack(">I",zlib.crc32(tag+data)&0xffffffff)
w=h=32
data=b"".join(b"\0"+bytes((30,160,220))*w for _ in range(h))
(root/"Decor.png").write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",w,h,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(data))+chunk(b"IEND",b""))
stream=b"0.2 0.7 0.3 rg\n0 0 72 72 re f\n"
objects=[b"<< /Type /Catalog /Pages 2 0 R >>",b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 72 72] /Contents 4 0 R /Resources << >> >>",
         b"<< /Length "+str(len(stream)).encode()+b" >>\nstream\n"+stream+b"endstream"]
pdf=bytearray(b"%PDF-1.4\n");offsets=[]
for i,obj in enumerate(objects,1):
    offsets.append(len(pdf));pdf+=("%d 0 obj\n"%i).encode()+obj+b"\nendobj\n"
xref=len(pdf);pdf+=b"xref\n0 5\n0000000000 65535 f \n"
for offset in offsets:pdf+=("%010d 00000 n \n"%offset).encode()
pdf+=("trailer\n<< /Size 5 /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n"%xref).encode()
(root/"Decor.pdf").write_bytes(pdf)
DECOR
a shell mkdir -p /sdcard/Download/EdgeSwitchDecorQA
a push "$decor/Decor.png" /sdcard/Download/EdgeSwitchDecorQA/Decor.png
a push "$decor/Decor.pdf" /sdcard/Download/EdgeSwitchDecorQA/Decor.pdf
a push "$2" /sdcard/Download/EdgeSwitchDecorQA/Decor.apk
tap Browse
tap 'Storage home'
file_row_tap '▸  Download'
file_row_tap '▸  EdgeSwitchDecorQA'
file_row_xy 'Decor.png thumbnail' >/dev/null
file_row_xy 'Decor.pdf thumbnail' >/dev/null
file_row_xy 'Decor.apk thumbnail' >/dev/null
echo 'PASS: actual visible row image, PDF and APK thumbnails loaded from authorized shared storage.'


# A synthetic DocumentsProvider exposes the real 31,831-entry folder size
# reported by the user, without writing thousands of files to the phone.
a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE deny
a shell am force-stop "$pkg"
open_panel
tap 'Choose folder'
chosen=''
for _ in {1..12}; do
    if chosen=$(fixture_picker_ready 'Large nested folder'); then break; fi
    if p=$(xy 'EdgeSwitch large directory'); then a shell input tap $p
    elif p=$(xy 'Show roots|Open navigation drawer|Show navigation drawer'); then a shell input tap $p; fi
    sleep .6
done
[[ -n "$chosen" ]]
a shell input tap $chosen
confirmed=0
for _ in {1..10}; do
    if p=$(xy Allow); then a shell input tap $p; confirmed=1; break; fi
    if p=$(fixture_picker_ready 'Large nested folder'); then a shell input tap $p; fi
    sleep .6
done
[[ "$confirmed" == 1 ]]
start=$(date +%s%3N)
waitxy 'Batch-00000.txt' >/dev/null
first=$(( $(date +%s%3N)-start ))
# Select a real visible file even if the full collection is still loading.
tap 'Batch-00000.txt'
waitxy 'Large fixture file 00000*' >/dev/null
opened=$(( $(date +%s%3N)-start-first ))
tap 'Back to files'
reload=$(date +%s%3N)
waitxy '31831 items' >/dev/null
complete=$(( $(date +%s%3N)-reload ))
waitxy '1 folder · 31830 files' >/dev/null
tap 'Select all'
waitxy '31831 selected*' >/dev/null
file_row_xy 'Deselect Batch-00000.txt' >/dev/null
tap 'Deselect Batch-00000.txt'
waitxy '31830 selected*' >/dev/null
tap 'Select all'
waitxy '31831 selected*' >/dev/null
tap 'Select all'
# Disabled zero-count control remains visible in the actual UI; never execute a bulk action.
waitxy '0 selected' >/dev/null
echo 'PASS: 31,831 lazy live selections and single-item exclusion without storing a selected object for each row.'
printf 'first_visible_ms=%s\nfirst_visible_to_exact_preview_ms=%s\nfull_directory_reload_ms=%s\n' "$first" "$opened" "$complete" | tee diagnostics/file-large-performance.txt
echo 'PASS: 31,831-entry directory returns live results, opens an exact file, and completes with every item and correct counts.'
