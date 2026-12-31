#!/usr/bin/env bash
# Real touch interactions and selected-file operations on disposable emulators only.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/files-list-navigation.sh
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}; pkg=za.co.edgeswitch.sidebar; handler=za.co.edgeswitch.filehandler
qadir=""
a(){ timeout 30 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /data/local/tmp/edgeswitch-selection.xml; a shell uiautomator dump /data/local/tmp/edgeswitch-selection.xml >/dev/null 2>&1 || return; a exec-out cat /data/local/tmp/edgeswitch-selection.xml; }
diag(){ dump > diagnostics/selection-ui.xml || true; a shell dumpsys window windows > diagnostics/selection-windows.txt || true; a shell logcat -d -s AndroidRuntime:E > diagnostics/selection-crashes.txt || true; a shell dumpsys activity uri-permissions > diagnostics/selection-grants.txt || true; }
trap diag ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
need=sys.argv[1].casefold().split("|")
for n in E.parse(sys.stdin).iter("node"):
 vals=[n.get(k,"").casefold() for k in ("text","content-desc")]
 if any(any(v.startswith(p[:-1]) if p.endswith("*") else v==p for p in need) for v in vals):
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>x and b>y: print((x+r)//2,(y+b)//2);break
else:sys.exit(1)
' "$1" 2>/dev/null; }
waitxy(){ for _ in {1..12}; do if xy "$1"; then return;fi;sleep .35;done; echo "No UI match $1" >&2;return 1; }
tap(){ local pos; pos=$(waitxy "$1"); a shell input tap $pos; }
tap_detail(){
    local p hit _
    for _ in {1..12};do
        if p=$(xy "$1");then a shell input tap $p;return;fi
        p=$(dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if n.get("class")=="android.widget.ScrollView" and n.get("scrollable")=="true":
  x,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if b-t>30:print((x+r)//2,t+(b-t)*4//5,(x+r)//2,t+(b-t)//4);break
else:sys.exit(1)' 2>/dev/null) || break
        a shell input swipe $p 420;sleep .35
    done
    tap "$1"
}
mark_file(){ file_row_tap "Select $1"; }
selected(){ waitxy "$1 selected*" >/dev/null; }
back_list(){
    # The actual sidebar always shows its fixed Back footer. A long Details report
    # can span dozens of pages; do not scroll all the way to its redundant Back button.
    local pos
    if pos=$(xy 'Back');then a shell input tap $pos
    else a shell input keyevent KEYCODE_BACK;fi
    waitxy 'Select all|No favorites*|No opened files*' >/dev/null
}
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
open_panel(){ open_files_panel; }
setup(){
    a install -r --no-incremental "$1"
    a install -r --no-incremental "$2"
    a shell pm clear "$pkg"
    a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
    a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE allow
    a shell input keyevent KEYCODE_WAKEUP
    a shell wm dismiss-keyguard
}
setup "${1:-build/emulator-app.apk}" "${2:-build/emulator-file-handler.apk}"

# Android's virtual removable public media is created by vold, not a fake
# Java StorageVolume. Do not silently skip when this emulator lacks it.
before_disks=$(a shell sm list-disks | tr -d '\r')
a shell sm set-virtual-disk true
uuid=''; volume_id=''
for wait in {1..30};do
    line=$(a shell sm list-volumes public | tr -d '\r' | awk '$2=="mounted" && $3!="null"{print $1,$3;exit}')
    if [[ -n "$line" ]];then read -r volume_id uuid <<< "$line";break;fi
    if [[ "$wait" == 8 ]];then
        # Only format a new emulator disk created by this test; never touch
        # preexisting disks. Some emulator builds do not auto-format.
        candidate=$(a shell sm list-disks | tr -d '\r' | while IFS= read -r disk;do
            if [[ "$disk" == disk:* ]]&&! grep -Fxq "$disk" <<< "$before_disks";then printf '%s\n' "$disk";fi
        done)
        if [[ "$candidate" == disk:* && "$candidate" != *$'\n'* ]];then a shell sm partition "$candidate" public;fi
    fi
    sleep 2
done
[[ -n "$uuid" && "$uuid" =~ ^[[:alnum:]-]+$ ]]
qadir="/storage/$uuid/EdgeSwitchSdQA"
a shell mkdir -p "$qadir/Folder"
a shell "printf sd-alpha-contents > '$qadir/SdAlpha.txt';printf sd-beta-contents > '$qadir/SdBeta.txt';printf sd-nested-contents > '$qadir/Folder/Nested.txt';printf sd-preserve > '$qadir/Keep.txt'"
a shell sm list-volumes all > diagnostics/sd-platform-volumes.txt
a shell dumpsys mount > diagnostics/sd-platform-mount.txt
open_panel
tap Storage
waitxy "Removable storage · $uuid" >/dev/null
# Identify the actual clickable row immediately below UUID metadata, not an
# assumed localized card description.
card_label(){
 dump | python3 -c '
import sys,xml.etree.ElementTree as E
nodes=list(E.parse(sys.stdin).iter("node"));marker="Removable storage · "+sys.argv[1]
for i,n in enumerate(nodes):
 if n.get("text")==marker:
  for v in nodes[i+1:]:
   if v.get("clickable")=="true" and v.get("text"):
    print(v.get("text"));sys.exit(0)
sys.exit(1)' "$uuid"
}
title=$(card_label)
[[ -n "$title" && "$title" != "Choose folder"* ]]
if [[ ${SD_PHASE:-operations} == denied ]];then
    a shell input keyevent KEYCODE_HOME
    a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE deny
    a shell am force-stop "$pkg"
    open_panel
    waitxy "Removable storage · $uuid" >/dev/null
    waitxy "$title · Connected, direct access unavailable" >/dev/null
    tap_detail "Choose folder on $title"
    waitxy 'Use this folder' >/dev/null
    dump > diagnostics/sd-picker-ui.xml
    # The native volume-specific root picker should start on the card.
    waitxy 'EdgeSwitchSdQA' >/dev/null
    tap 'EdgeSwitchSdQA'
    tap 'Use this folder'
    waitxy Allow >/dev/null
    tap Allow
    file_row_xy SdAlpha.txt >/dev/null
    file_row_tap SdAlpha.txt
    waitxy 'sd-alpha-contents' >/dev/null
    echo 'PASS_SD_DENIED: direct permission denied, real removable card still displayed, selected folder SAF grant and exact read.'
    exit 0
fi
tap "$title"
file_row_tap '▸  EdgeSwitchSdQA'
waitxy '4 items' >/dev/null
selected 0
if [[ ${SD_PHASE:-operations} == removal ]];then
    mark_file SdAlpha.txt;selected 1
    a shell sm unmount "$volume_id"
    for _ in {1..20};do
        if ! a shell sm list-volumes public | grep -F "$volume_id mounted";then break;fi
        sleep 1
    done
    waitxy 'Storage' >/dev/null
    # Stale selection cannot be used post-ejection. Storage screen remains
    # usable even when the card disappears from platform descriptors.
    waitxy 'Refresh storage' >/dev/null
    if xy 'Selected file actions, 1 selected';then exit 1;fi
    a shell sm mount "$volume_id"
    for _ in {1..20};do
        if a shell sm list-volumes public | grep -F "$volume_id mounted";then break;fi
        sleep 1
    done
    waitxy "Removable storage · $uuid" >/dev/null
    tap "$title"
    file_row_tap '▸  EdgeSwitchSdQA'
    waitxy '4 items' >/dev/null
    selected 0
    echo 'PASS_SD_REMOVAL: actual vold unmount and remount, stale selection discarded, root and contents restored.'
    exit 0
fi
mark_file SdAlpha.txt;mark_file SdBeta.txt;selected 2
tap 'Selected file actions, 2 selected';tap_detail 'Add to favorites'
waitxy 'Adding favorites finished: 2 succeeded, 0 failed*' >/dev/null
back_list
tap Favorites;waitxy '2 favorites' >/dev/null
file_row_xy 'Select SdAlpha.txt' >/dev/null
tap Browse;waitxy '4 items' >/dev/null
mark_file SdAlpha.txt;mark_file SdBeta.txt;mark_file Folder
tap 'Selected file actions, 3 selected';tap_detail 'Create ZIP archive…'
tap_detail 'Create ZIP'
waitxy 'ZIP created:*' >/dev/null
back_list
archive=$(a shell "ls '$qadir'/Archive-*.zip" | tr -d '\r')
a pull "$archive" diagnostics/sd-selection.zip >/dev/null
python3 - <<'ZIP'
import zipfile
with zipfile.ZipFile('diagnostics/sd-selection.zip') as z:
 assert set(z.namelist())=={'SdAlpha.txt','SdBeta.txt','Folder/','Folder/Nested.txt'},z.namelist()
 assert z.read('SdAlpha.txt')==b'sd-alpha-contents'
 assert z.read('SdBeta.txt')==b'sd-beta-contents'
 assert z.read('Folder/Nested.txt')==b'sd-nested-contents'
 assert z.testzip() is None
ZIP
mark_file SdAlpha.txt;mark_file SdBeta.txt;tap 'Selected file actions, 2 selected';tap_detail Share
waitxy 'Share with EdgeSwitch' >/dev/null
tap_detail 'Fixture Text Reader*'
waitxy 'SHARE_OK 2*' >/dev/null
dump | python3 -c 'import sys,xml.etree.ElementTree as E;t="\n".join(n.get("text","") for n in E.parse(sys.stdin).iter("node"));assert all(x in t for x in ("SHARE_OK 2","sd-alpha-contents","sd-beta-contents")) and "SHARE_FAILED" not in t,t'
a shell input keyevent KEYCODE_HOME
open_panel
file_row_xy SdBeta.txt >/dev/null
mark_file SdBeta.txt;tap 'Selected file actions, 1 selected';tap_detail 'Delete…';tap_detail 'Delete permanently'
waitxy 'Deleting finished: 1 succeeded, 0 failed*' >/dev/null
a shell "test ! -e '$qadir/SdBeta.txt';test \"\$(cat '$qadir/Keep.txt')\" = sd-preserve;test \"\$(cat '$qadir/SdAlpha.txt')\" = sd-alpha-contents"
back_list
tap Storage;tap 'Internal storage';file_row_xy '▸  Download' >/dev/null
echo 'PASS_SD_OPS: actual mounted public removable volume, primary switching, favorites, read-only share, exact ZIP, selected delete.'
