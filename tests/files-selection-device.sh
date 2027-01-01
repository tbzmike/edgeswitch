#!/usr/bin/env bash
# Real touch interactions and selected-file operations on disposable emulators only.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
source tests/files-list-navigation.sh
source tests/sidebar-tab-navigation.sh
adb=${ADB:-adb}; ev=${EV:-emulator-5554}; pkg=za.co.edgeswitch.sidebar; handler=za.co.edgeswitch.filehandler
qadir=/sdcard/Download/EdgeSwitchSelectionQA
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
# Keyboard insertion can be asynchronous immediately when a dialog opens.
# Never commit a destructive filesystem operation until the exact intended
# value is visibly present in the focused, actual text editor.
file_editor(){ dump | python3 -c '
import sys,xml.etree.ElementTree as E
nodes=[n for n in E.parse(sys.stdin).iter("node") if n.get("class")=="android.widget.EditText" and n.get("focused")=="true"]
assert len(nodes)==1,nodes
print(nodes[0].get("text",""),end="")
' 2>/dev/null; }
enter_file_name(){
    local want=$1 got _ j focused
    for _ in {1..5};do
        tap 'File name';focused=0
        for j in {1..8};do if got=$(file_editor);then focused=1;break;fi;sleep .3;done
        [[ "$focused" == 1 ]] || continue
        a shell input keycombination 113 29
        sleep .3
        a shell input text "$want"
        sleep .6
        if got=$(file_editor);then [[ "$got" == "$want" ]] && return;fi
    done
    echo "Expected complete editor text $want before confirmation; actual ${got:-not-focused}" >&2
    return 1
}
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
if [[ ${FILE_SELECTION_SAF:-0} == 1 ]];then
    a install -r --no-incremental "${3:-build/emulator-fixture.apk}"
    a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE deny
    open_panel
    tap 'Choose folder'
    fixture_picker_ready(){
      dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
nodes=list(E.parse(sys.stdin).iter("node"))
if any(n.get("text", "").casefold()=="open from" for n in nodes):sys.exit(1)
if not any(n.get("text", "")=="Clips" for n in nodes):sys.exit(1)
for n in nodes:
 if n.get("text", "").casefold()=="use this folder" and n.get("enabled")=="true":
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")));print((x+r)//2,(y+b)//2);break
else:sys.exit(1)' 2>/dev/null
    }
    chosen=''
    for _ in {1..12};do
        if chosen=$(fixture_picker_ready);then break;fi
        if p=$(xy 'EdgeSwitch QA files');then a shell input tap $p
        elif p=$(xy 'Show roots|Open navigation drawer|Show navigation drawer');then a shell input tap $p;fi
        sleep .6
    done
    [[ -n "$chosen" ]]
    a shell input tap $chosen
    confirmed=0
    for _ in {1..10};do
        if p=$(xy Allow);then a shell input tap $p;confirmed=1;break;fi
        if p=$(fixture_picker_ready);then a shell input tap $p;fi
        sleep .6
    done
    [[ "$confirmed" == 1 ]]
    file_row_xy Alpha.md >/dev/null
    mark_file Alpha.md;selected 1;tap 'Selected file actions, 1 selected';tap_detail 'Delete…';tap_detail 'Delete permanently'
    waitxy 'Deleting finished: 0 succeeded, 1 failed*' >/dev/null
    back_list;file_row_xy Alpha.md >/dev/null
    mark_file Alpha.md;tap 'Selected file actions, 1 selected';tap_detail 'Create ZIP archive…';tap_detail 'Create ZIP'
    waitxy 'ZIP not created:*' >/dev/null
    back_list;file_row_xy Alpha.md >/dev/null
    mark_file Alpha.md;tap 'Selected file actions, 1 selected';tap_detail 'Add to favorites';waitxy 'Adding favorites finished: 1 succeeded, 0 failed*' >/dev/null
    back_list;tap Favorites;waitxy '1 favorite' >/dev/null
    file_row_tap Alpha.md;waitxy 'Alpha QA note*' >/dev/null
    echo 'PASS_SELECTION_SAF: actual picker, read-only provider denied destructive creation/deletion, favorite and exact preview still work.'
    exit 0
fi
a shell rm -rf "$qadir"
a shell mkdir -p "$qadir/Dest" "$qadir/Subfolder"
a shell "printf alpha-selection-contents > '$qadir/BatchAlpha.txt';printf beta-selection-contents > '$qadir/BatchBeta.txt';printf preserve-unselected > '$qadir/Keep.txt';printf nested-contents > '$qadir/Subfolder/Nested.txt'; for i in \$(seq 0 23);do printf filler > '$qadir/Filler-'\$(printf %02d \$i).txt;done"
# A launcher transition can remove a newly opened overlay before the first
# filesystem listing. Retry only this fixture setup, never a file operation.
ready_fixture=0
for _ in {1..3};do
    a shell input keyevent KEYCODE_HOME; sleep 1
    if ! open_panel||! panel;then continue;fi
    if ! tap 'Storage home';then continue;fi
    if ! panel||! file_row_xy '▸  Download' >/dev/null||! panel;then continue;fi
    if ! file_row_tap '▸  Download'||! panel;then continue;fi
    if ! file_row_xy '▸  EdgeSwitchSelectionQA' >/dev/null||! panel;then continue;fi
    if ! file_row_tap '▸  EdgeSwitchSelectionQA'||! panel;then continue;fi
    if waitxy '29 items' >/dev/null&&panel;then ready_fixture=1;break;fi
 done
[[ "$ready_fixture" == 1 ]]
selected 0
phase=${FILE_SELECTION_PHASE:-all}
case "$phase" in all|scope|scope-basic|recents|share|archive|mutate|floating) ;; *) echo "Invalid selection test phase" >&2; exit 1;; esac
if [[ "$phase" == all || "$phase" == scope || "$phase" == scope-basic ]];then
mark_file BatchAlpha.txt
selected 1
# UI checkbox state, not merely an internal selection count.
waitxy 'Deselect BatchAlpha.txt' >/dev/null
mark_file BatchBeta.txt
selected 2
file_row_xy 'Select Filler-23.txt' >/dev/null
selected 2
file_row_xy 'Deselect BatchAlpha.txt' >/dev/null
file_row_xy 'Deselect BatchBeta.txt' >/dev/null
tap 'Select all'
selected 29
file_row_xy 'Deselect Filler-23.txt' >/dev/null
file_row_xy 'Deselect Subfolder' >/dev/null
tap 'Selected file actions, 29 selected'
tap_detail 'Details'
waitxy 'Details · 29 selected' >/dev/null
details_seen=0
for _ in {1..12};do
    if dump | python3 -c 'import sys,xml.etree.ElementTree as E;t="\n".join(n.get("text","") for n in E.parse(sys.stdin).iter("node"));assert "2 folders · 27 files" in t and "Known selected file sizes:" in t,t';then details_seen=1;break;fi
    sleep .35
done
[[ "$details_seen" == 1 ]]
back_list
selected 0
# Normal row tap still opens its exact local preview, not selection.
file_row_tap BatchAlpha.txt
waitxy 'alpha-selection-contents' >/dev/null
back_list
selected 0
# Search scope: all means only the filtered listing.
tap 'Search files'
tap 'Search files and folders'
a shell input text Batch
tap Search
waitxy '2 items' >/dev/null
tap 'Select all'
selected 2
tap Favorites
waitxy 'No favorites*' >/dev/null
tap Browse
waitxy '2 items' >/dev/null
selected 0
tap 'Search files'
waitxy '29 items' >/dev/null
selected 0
# Favorite two files in one operation; remove one bookmark without deleting the file.
mark_file BatchAlpha.txt;mark_file BatchBeta.txt;tap 'Selected file actions, 2 selected';tap_detail 'Add to favorites'
waitxy 'Adding favorites finished: 2 succeeded, 0 failed*' >/dev/null
back_list
tap Favorites
waitxy '2 favorites' >/dev/null
selected 0
mark_file BatchAlpha.txt;tap 'Selected file actions, 1 selected';tap_detail 'Remove from favorites'
waitxy 'Removing favorites finished: 1 succeeded, 0 failed*' >/dev/null
back_list
waitxy '1 favorite' >/dev/null
a shell test -f "$qadir/BatchAlpha.txt"
tap Browse
waitxy '29 items' >/dev/null
echo 'PASS_SELECTION_SCOPE_BASIC: individual and select all, recycled checkbox state, filtered scope, tab changes, details, normal open, and favorites.'
fi
if [[ "$phase" == all || "$phase" == scope || "$phase" == recents ]];then
# A latest list is time-ordered; a particular file name may legitimately be
# offscreen when many synthetic files have the same timestamp. Select an actual
# visible synthetic row. Opened history then verifies the exact previously opened document.
if [[ "$phase" == recents ]];then
    file_row_tap BatchAlpha.txt;waitxy alpha-selection-contents >/dev/null;back_list
fi
tap Recents
visible_synthetic(){
 dump | python3 -c 'import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 d=n.get("content-desc", "")
 if n.get("class")=="android.widget.CheckBox" and re.fullmatch(r"Select (BatchAlpha\.txt|BatchBeta\.txt|Keep\.txt|Nested\.txt|Filler-\d+\.txt)",d):
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>l and b-t>=50:print(d);break
else:sys.exit(1)' 2>/dev/null
}
chosen=''
for _ in {1..16};do
    if chosen=$(visible_synthetic);then break;fi
    file_scroll forward||true;sleep .35
done
[[ -n "$chosen" ]]
tap "$chosen";selected 1;waitxy "Deselect ${chosen#Select }" >/dev/null
# Switching to the other Recents scope clears selection and presents exact opened Alpha.
tap 'Opened history'
file_row_xy 'Select BatchAlpha.txt' >/dev/null
selected 0
mark_file BatchAlpha.txt;selected 1;waitxy 'Deselect BatchAlpha.txt' >/dev/null
tap Browse
waitxy '29 items' >/dev/null
selected 0
echo 'PASS_SELECTION_RECENTS: real latest visible item, exact opened-history file, and scope changes clear choices.'
fi
if [[ "$phase" == all || "$phase" == share ]];then
# Native multi-file chooser sends both exact readable URIs and no write grants.
mark_file BatchAlpha.txt;mark_file BatchBeta.txt;tap 'Selected file actions, 2 selected';tap_detail Share
waitxy 'Share with EdgeSwitch' >/dev/null
tap_detail 'Fixture Text Reader*'
waitxy 'SHARE_OK 2*' >/dev/null
dump | python3 -c 'import sys,xml.etree.ElementTree as E; t="\n".join(n.get("text","") for n in E.parse(sys.stdin).iter("node"));assert "SHARE_OK 2" in t and "alpha-selection-contents" in t and "beta-selection-contents" in t and "SHARE_FAILED" not in t,t'
a shell input keyevent KEYCODE_HOME
open_panel
waitxy '29 items' >/dev/null
# Multiple Open with uses only compatible SEND_MULTIPLE, including frozen targets.
a shell pm disable-user --user 0 "$handler"
mark_file BatchAlpha.txt;mark_file BatchBeta.txt;tap 'Selected file actions, 2 selected';tap_detail 'Open with · multiple files'
waitxy 'Open multiple files with' >/dev/null
waitxy 'Fixture Text Reader*' >/dev/null
dump | python3 -c 'import sys,xml.etree.ElementTree as E;t="\n".join(n.get(k,"") for n in E.parse(sys.stdin).iter("node") for k in ("text","content-desc"));assert "Fixture Text Reader" in t and "frozen" in t.casefold(),t'
tap_detail Cancel
a shell pm enable --user 0 "$handler"
a shell input keyevent KEYCODE_HOME
open_panel
waitxy '29 items' >/dev/null
echo 'PASS_SELECTION_SHARE: exact multiple read-only URI attachments and frozen compatible multi-file chooser.'
fi
if [[ "$phase" == all || "$phase" == archive ]];then
# ZIP contains selected files and nested folder only, without changing originals.
mark_file BatchAlpha.txt;mark_file BatchBeta.txt;mark_file Subfolder;tap 'Selected file actions, 3 selected';tap_detail 'Create ZIP archive…'
waitxy 'Create ZIP of 3 selected items' >/dev/null
tap_detail 'Create ZIP'
waitxy 'ZIP created:*' >/dev/null
back_list
archive=$(a shell "ls '$qadir'/Archive-*.zip" | tr -d '\r')
[[ $(wc -l <<< "$archive") == 1 ]]
a pull "$archive" diagnostics/selection-created.zip >/dev/null
python3 - <<'PY'
import zipfile
with zipfile.ZipFile('diagnostics/selection-created.zip') as z:
 assert sorted(z.namelist())==['BatchAlpha.txt','BatchBeta.txt','Subfolder/','Subfolder/Nested.txt'],z.namelist()
 assert z.read('BatchAlpha.txt')==b'alpha-selection-contents'
 assert z.read('BatchBeta.txt')==b'beta-selection-contents'
 assert z.read('Subfolder/Nested.txt')==b'nested-contents'
 assert z.testzip() is None
PY
# A second archive with an existing filename must not alter the original ZIP.
archive_name=${archive##*/}
mark_file BatchBeta.txt;tap 'Selected file actions, 1 selected';tap_detail 'Create ZIP archive…'
enter_file_name "$archive_name"
tap_detail 'Create ZIP'
waitxy 'ZIP not created:*' >/dev/null
back_list
a pull "$archive" diagnostics/selection-existing-after.zip >/dev/null
cmp diagnostics/selection-created.zip diagnostics/selection-existing-after.zip
echo 'PASS_SELECTION_ARCHIVE: exact nested ZIP and existing archive preserved on filename collision.'
fi
if [[ "$phase" == all || "$phase" == mutate ]];then
# Batch copy into named destination, reject overwriting existing files.
mark_file BatchAlpha.txt;mark_file BatchBeta.txt;tap 'Selected file actions, 2 selected';tap_detail 'Copy to another folder'
file_row_tap '▸  Dest'
tap 'Paste 2 (copy)';tap_detail 'Copy here'
waitxy 'Copying finished: 2 succeeded, 0 failed*' >/dev/null
back_list
a shell "test \"\$(cat '$qadir/Dest/BatchAlpha.txt')\" = alpha-selection-contents; test \"\$(cat '$qadir/Dest/BatchBeta.txt')\" = beta-selection-contents"
tap Up
mark_file BatchAlpha.txt;tap 'Selected file actions, 1 selected';tap_detail 'Copy to another folder';file_row_tap '▸  Dest';tap 'Paste 1 (copy)';tap_detail 'Copy here'
waitxy 'Copying finished: 0 succeeded, 1 failed*' >/dev/null
back_list
a shell "test \"\$(cat '$qadir/Dest/BatchAlpha.txt')\" = alpha-selection-contents"
tap Up
# Real move to same shared volume.
mark_file Keep.txt;tap 'Selected file actions, 1 selected';tap_detail 'Move to another folder';file_row_tap '▸  Dest';tap 'Paste 1 (move)';tap_detail 'Move here'
waitxy 'Moving finished: 1 succeeded, 0 failed*' >/dev/null
back_list
a shell "test ! -e '$qadir/Keep.txt';test \"\$(cat '$qadir/Dest/Keep.txt')\" = preserve-unselected"
# Rename one selected file; no broad editing permissions forwarded.
mark_file Keep.txt;tap 'Selected file actions, 1 selected';tap_detail 'Rename…'
enter_file_name RenamedKeep.txt
tap_detail Rename
waitxy 'Renaming finished: 1 succeeded, 0 failed*' >/dev/null
back_list
a shell "test ! -e '$qadir/Dest/Keep.txt';test \"\$(cat '$qadir/Dest/RenamedKeep.txt')\" = preserve-unselected"
tap Up
# Delete cancellation must leave real files intact; confirmation must affect only selected paths.
mark_file BatchAlpha.txt;mark_file Subfolder;tap 'Selected file actions, 2 selected';tap_detail 'Delete…';waitxy 'Permanently delete 2 selected items?' >/dev/null
tap_detail Cancel
a shell test -f "$qadir/BatchAlpha.txt";a shell test -f "$qadir/Subfolder/Nested.txt"
mark_file BatchAlpha.txt;mark_file Subfolder;tap 'Selected file actions, 2 selected';tap_detail 'Delete…';tap_detail 'Delete permanently'
waitxy 'Deleting finished: 2 succeeded, 0 failed*' >/dev/null
back_list
a shell "test ! -e '$qadir/BatchAlpha.txt';test ! -e '$qadir/Subfolder';test -f '$qadir/BatchBeta.txt';test -f '$qadir/Dest/BatchAlpha.txt'"
if [[ "$phase" == all ]];then a shell test -f "$archive";fi
echo 'PASS_SELECTION_OPERATIONS: real copy/move/rename, no overwrite, canceled delete and precise deletion.'
fi
if [[ "$phase" == all || "$phase" == floating ]];then
# Independent floating Files overlay still renders checkboxes at minimum width.
tap 'Files options';tap 'Floating window';waitxy 'Close floating Files' >/dev/null
read -r x y <<< "$(waitxy 'Resize floating Files window')"
a shell input swipe "$x" "$y" "$((x-160))" "$((y-80))" 500
file_row_xy 'Select BatchBeta.txt' >/dev/null
mark_file BatchBeta.txt;selected 1;tap 'Selected file actions, 1 selected';tap_detail Details
waitxy 'Details · 1 selected' >/dev/null
back_list;selected 0
tap 'Close floating Files'
echo 'PASS_SELECTION_FLOATING: independent resized floating window selection and contextual actions.'
fi
