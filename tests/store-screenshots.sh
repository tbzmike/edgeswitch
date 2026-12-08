#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
mkdir -p store-screens
pkg=za.co.edgeswitch.sidebar
trap 'adb logcat -d -s AndroidRuntime:E > store-screens/failure-log.txt || true' ERR
adb install --no-incremental -r build/store.apk
adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
dump(){
  adb shell uiautomator dump /sdcard/store-ui.xml >/dev/null
  adb exec-out cat /sdcard/store-ui.xml > /tmp/store-ui.xml
}
xy(){
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for e in ET.parse("/tmp/store-ui.xml").iter("node"):
    if sys.argv[1] in (e.get("text"),e.get("content-desc")):
        x,y,r,b=map(int,re.findall(r"\d+",e.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit(1)
PY
}
tap(){
  local pt
  for _ in {1..12}; do
    dump
    if pt=$(xy "$1"); then adb shell input tap $pt; return 0; fi
    sleep .5
  done
  echo "UI label not found: $1" >&2; return 1
}
adb shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
tap 'All apps'
dump
# Back goes to the shown Android keyboard, not to an obscured overlay control.
if adb shell dumpsys input_method | grep -F 'mInputShown=true' > /dev/null; then
  adb shell input keyevent KEYCODE_BACK
fi
dump
xy 'All apps' >/dev/null
if grep -Eq 'Emoji|SMILEYS' /tmp/store-ui.xml; then
  echo 'Keyboard still visible over the sidebar' >&2
  exit 1
fi
xy 'All apps' >/dev/null
adb exec-out screencap -p > store-screens/01-app-sidebar.png
tap 'Search apps & settings'
adb shell input text 'defrost%sall'
for _ in {1..10}; do
  dump
  if grep -Fq 'Selected apps only · EdgeSwitch Freezer' /tmp/store-ui.xml; then break; fi
  sleep .5
done
grep -Fq 'Selected apps only · EdgeSwitch Freezer' /tmp/store-ui.xml
# Back goes to the shown Android keyboard, not to an obscured overlay control.
if adb shell dumpsys input_method | grep -F 'mInputShown=true' > /dev/null; then
  adb shell input keyevent KEYCODE_BACK
fi
dump
xy 'All apps' >/dev/null
if grep -Eq 'Emoji|SMILEYS' /tmp/store-ui.xml; then
  echo 'Keyboard still visible over the sidebar' >&2
  exit 1
fi
grep -Fq 'Selected apps only · EdgeSwitch Freezer' /tmp/store-ui.xml
adb exec-out screencap -p > store-screens/02-search-shortcuts.png
adb shell input keyevent KEYCODE_HOME
adb shell am start -W -n "$pkg/.MainActivity"
for _ in {1..9}; do
  dump
  if xy 'Auto Freeze' >/dev/null; then break; fi
  adb shell input swipe 470 1530 470 950 350
done
tap 'Auto Freeze'
for _ in {1..10}; do
  dump
  if xy 'Manage user and system apps' >/dev/null; then break; fi
  sleep .5
done
xy 'Manage user and system apps' >/dev/null
adb exec-out screencap -p > store-screens/03-auto-freeze.png
