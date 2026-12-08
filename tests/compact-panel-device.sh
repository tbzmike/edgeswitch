#!/usr/bin/env bash
# Disposable emulator only: tests the settings switch and the floating overlay.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
pkg=za.co.edgeswitch.sidebar
a(){ timeout 32 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
tmp=$(mktemp)
mkdir -p diagnostics
trap 'rm -f "$tmp"' EXIT
trap 'cp "$tmp" diagnostics/compact-panel-ui.xml; a shell dumpsys window windows >diagnostics/compact-panel-windows.txt || true' ERR
dump(){
    a shell rm -f /sdcard/es-compact-ui.xml
    a shell uiautomator dump /sdcard/es-compact-ui.xml >/dev/null 2>&1
    a exec-out cat /sdcard/es-compact-ui.xml >"$tmp"
}
node(){
    python3 - "$tmp" "$1" "${2:-center}" <<'PY'
import sys,re,xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter("node"):
    if sys.argv[2] in (n.get("text"), n.get("content-desc")):
        x,y,X,Y=map(int,re.findall(r"\d+", n.get("bounds","")))
        if X>x and Y>y:
            print(y if sys.argv[3]=="top" else f"{(x+X)//2} {(y+Y)//2}")
            sys.exit(0)
sys.exit(1)
PY
}
tap(){ local xy; xy=$(node "$1"); a shell input tap $xy; }
open_panel(){
    a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
    for _ in {1..8}; do
        if dump && node 'Refresh EdgeSwitch data' >/dev/null; then return; fi
        sleep .4
    done
    return 1
}
settings(){
    a shell am start -W -n "$pkg/.MainActivity"
    for _ in {1..8}; do
        dump
        if node 'Compact panel' >/dev/null; then return; fi
        a shell input swipe 330 1280 330 620 350
    done
    return 1
}
a install -r --no-incremental "$1"
a shell pm clear "$pkg"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
open_panel
node 'Notifications last imported: Never'
normal=$(( $(node 'Pinned' top) - $(node 'Refresh EdgeSwitch data' top) ))
a shell input keyevent KEYCODE_HOME
settings
tap 'Compact panel'
open_panel
if node 'Notifications last imported: Never'; then echo 'Compact header still shows timestamp row'; exit 1; fi
node '↻'
node 'Notification archive'
node 'App usage'
node 'Search apps & settings'
compact=$(( $(node 'Pinned' top) - $(node 'Refresh EdgeSwitch data' top) ))
(( compact < normal ))
# Holding an icon must not open the viewer; short tap still opens it.
read -r x y <<<"$(node 'Notification archive')"
a shell input swipe "$x" "$y" "$x" "$y" 850
dump
node 'Search apps & settings'
tap 'Notification archive'
dump
node 'Search notification text'
tap 'Back to EdgeSwitch panel'
dump
node '↻'
tap 'Pinned'
dump
node 'Pinned'
a shell input keyevent KEYCODE_HOME
settings
tap 'Compact panel'
open_panel
node 'Notifications last imported: Never'
node 'Refresh'
echo 'PASS: compact toggle shrinks the floating header, keeps accessible actions and navigation, and restores the normal header when disabled.'
