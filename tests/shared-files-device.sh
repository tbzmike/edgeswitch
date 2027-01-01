#!/usr/bin/env bash
# Disposable emulator only. Uses synthetic files in two separate shared folders on an emulator.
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
    dump > diagnostics/shared-files-ui.xml || true
    a shell dumpsys window windows > diagnostics/shared-files-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/shared-files-crashes.txt || true
}
trap diag ERR
source tests/sidebar-tab-navigation.sh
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
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
open_panel(){ open_files_panel; }
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE default
a shell pm disable-user --user 0 "$handler"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell mkdir -p /sdcard/Download /sdcard/Documents/EdgeSwitchSharedQA
a shell 'printf "Download QA note\n" > /sdcard/Download/EdgeSwitchQA.txt'
a shell 'printf "# Shared storage read-only QA\n" > /sdcard/Documents/EdgeSwitchSharedQA/SharedNote.md'
open_panel
tap 'Allow storage access'
tap 'Allow access to manage all files'
sleep .5
a shell input keyevent KEYCODE_BACK
waitxy 'Internal storage' >/dev/null
panel
file_row_tap '▸  Download|Download'
read -r x y <<< "$(file_row_xy 'EdgeSwitchQA.txt')"
a shell input swipe "$x" "$y" "$x" "$y" 740
tap 'Add to favorites'
tap Favorites
file_row_tap 'EdgeSwitchQA.txt'
waitxy 'Download QA note*' >/dev/null
tap 'Back to favorites'
tap Browse
tap Up
tap 'Search files'
tap 'Search files and folders'
a shell input text SharedNote
tap Search
file_row_tap 'SharedNote.md'
waitxy 'Shared storage read-only QA*' >/dev/null
tap 'Files options'
tap 'Full screen'
waitxy 'Shared storage read-only QA*' >/dev/null
tap 'Back to floating Files'
waitxy 'Shared storage read-only QA*' >/dev/null
panel
tap 'Open with'
tap 'Fixture Text Reader, frozen'
tap 'Enable and open file'
tap 'Enable manually in Android Settings'
a shell pm enable --user 0 "$handler"
a shell input keyevent KEYCODE_BACK
waitxy 'READ_ONLY_OK*' >/dev/null
dump | grep -F 'Shared storage read-only QA' >/dev/null
# The read grant belongs to the selected viewer Activity, not the whole package.
tap 'Close fixture viewer'
sleep .5
uri='content://za.co.edgeswitch.sidebar.sharedfiles/tree/primary/document/Documents%2FEdgeSwitchSharedQA%2FSharedNote.md'
a shell am start -W -a android.intent.action.VIEW -d "$uri" -t text/plain -n "$handler/.ReadActivity"
waitxy 'READ_FAILED: SecurityException*' >/dev/null
# Reaching the exact URI again without an Android grant must fail closed.
echo 'PASS: closed viewer loses the original exact read-only grant; reopening its URI without new authorization is denied.'
tap 'Close fixture viewer'
echo 'PASS: Android storage grant returns to floating Files, Download and Documents work without a folder pick, full-screen round-trip preserves preview, and a disabled reader opens the exact file with a read-only grant.'
