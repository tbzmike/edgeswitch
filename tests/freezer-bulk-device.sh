#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
companion=za.co.edgeswitch.dragfixture
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
mkdir -p diagnostics
trap 'adb logcat -d -s AndroidRuntime:E EdgeRecents > diagnostics/freezer-shortcuts-log.txt || true; adb shell dumpsys activity activities > diagnostics/freezer-activity.txt; adb shell locksettings clear --old 4826 >/dev/null 2>&1 || true' EXIT
snapshot(){
  adb shell uiautomator dump /sdcard/freezer-bulk.xml >/dev/null
  adb exec-out cat /sdcard/freezer-bulk.xml > diagnostics/freezer-shortcuts-ui.xml
}
pos(){
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as E
for n in E.parse("diagnostics/freezer-shortcuts-ui.xml").iter("node"):
    match=sys.argv[1]
    attributes=("text",) if match.startswith("text:") else ("text","content-desc")
    if match.startswith("text:"):
        if n.get("class")=="android.widget.EditText": continue
        match=match[5:]
    if any(re.search(match,n.get(a,""),re.I) for a in attributes):
        x,y,r,b=map(int,re.findall(r"\d+",n.attrib["bounds"]))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit(1)
PY
}
tap(){
  local xy
  for _ in {1..12}; do
    snapshot
    if xy=$(pos "$1"); then adb shell input tap $xy; return; fi
    sleep .35
  done
  echo "Not found: $1" >&2; return 1
}
review(){
  for _ in {1..12}; do
    snapshot
    if pos "^$1 all checked apps" >/dev/null; then return; fi
    sleep .35
  done
  echo "Did not reach $1 review" >&2; return 1
}
state(){
  local want="$1" got
  for _ in {1..20}; do
    adb shell dumpsys package "$fixture" | tr -d '\r' > diagnostics/bulk-fixture-state.txt
    got=$(sed -nE 's/^[[:space:]]*User 0:.*[[:space:]]enabled=([0-4])([[:space:]].*|$)/\1/p' diagnostics/bulk-fixture-state.txt | head -1)
    if [[ "$got" == "$want" ]]; then return; fi
    sleep 1
  done
  echo "Expected package state $want, observed $got" >&2; return 1
}
open_panel(){
  adb shell input keyevent KEYCODE_HOME
  adb shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
}
find_action(){
  open_panel
  tap '^(Search apps & settings|Search EdgeSwitch)$'
  adb shell input text "$1"
  tap "text:^$2$"
}
# The previous Shizuku test leaves the managed fixture enabled and the
# Freezer list visible. Select only that one app; no privilege prompts bypassed.
tap '^Edge Test App$'
tap '^Add to Auto Freeze list$'
state 1
adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow

no_review() {
  snapshot
  if pos '^(Freeze|Unfreeze) all checked apps' >/dev/null; then
    echo 'Unexpected review dialog'; return 1
  fi
  if adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity'       | grep -E '[./](FreezeAppsActivity|AutoFreezeActivity)'; then
    echo 'Unexpected Freezer screen'; return 1
  fi
}
credential() {
  for _ in {1..14}; do
    adb shell dumpsys activity activities > diagnostics/freezer-auth.txt
    if grep -Ei '(topResumedActivity|mCurrentFocus).*(ConfirmDeviceCredential|ConfirmLock|Biometric)' diagnostics/freezer-auth.txt >/dev/null; then
      no_review; return
    fi
    sleep .35
  done
  echo 'Did not reach system authentication'; return 1
}
authenticate() {
  credential
  snapshot
  if pos '^Use PIN$' >/dev/null; then tap '^Use PIN$'; fi
  adb shell input text 4826
  adb shell input keyevent KEYCODE_ENTER
}
companion_enabled() {
  adb shell pm list packages -e --user 0 "$companion" | tr -d '\r' | grep -Fx "package:$companion"
}
adb install -r --no-incremental build/emulator-drag-fixture.apk
adb shell pm enable --user 0 "$companion"

# A phone without a screen lock cannot run the quick action.
open_panel
tap '^Freeze all$'
sleep 2
state 1
no_review
adb shell locksettings set-pin 4826

find_action Freeze%sall 'Freeze all'
credential
state 1
adb shell input keyevent KEYCODE_BACK
sleep 2
state 1
no_review
echo 'PASS: search Freeze all prompts for system unlock; cancel leaves the package enabled.'

open_panel
tap '^Freeze all$'
authenticate
state 3
companion_enabled
no_review
echo 'PASS: the panel snowflake freezes only selected apps after device authentication, with no review.'

adb shell pm disable-user --user 0 "$companion"
find_action Unfreeze%sall 'Defrost all'
authenticate
state 1
adb shell pm list packages -d --user 0 "$companion" | tr -d '\r' | grep -Fx "package:$companion"
no_review
adb shell pm enable --user 0 "$companion"
echo 'PASS: searchable Unfreeze all resolves to Defrost all and re-enables only selected apps without review.'

find_action Freeze%sall 'Freeze all'
authenticate
state 3
companion_enabled
no_review
find_action Defrost%sall 'Defrost all'
authenticate
state 1
no_review
echo 'PASS: both exact search labels perform the authenticated quick action.'

# Exercise the same explicit activity/action used by the two launcher entries.
adb shell am start -W -a "$pkg.action.FREEZE_ALL" -n "$pkg/.FreezerShortcutEntryActivity"
review Freeze
tap '^Cancel$'
state 1
adb shell am start -W -a "$pkg.action.DEFROST_ALL" -n "$pkg/.FreezerShortcutEntryActivity"
review Unfreeze
tap '^Cancel$'
state 1
echo 'PASS: both launcher shortcuts open a review without altering packages.'
