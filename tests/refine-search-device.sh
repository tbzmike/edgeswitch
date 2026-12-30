#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 45 adb "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a install -r --no-incremental build/emulator-app.apk
a install -r --no-incremental build/emulator-fixture.apk
a shell pm clear "$pkg"
a shell pm enable --user 0 "$fixture"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
mkdir -p diagnostics
dump(){
  a shell uiautomator dump /sdcard/edgeswitch-refine.xml >/dev/null
  a exec-out cat /sdcard/edgeswitch-refine.xml
}
xy(){
  dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if sys.argv[1] in (n.get("text"),n.get("content-desc")) and n.get("enabled")=="true":
  x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>x and b>y:
   print((x+r)//2,(y+b)//2)
   break
else:sys.exit(1)
' "$1"
}
wait_for(){
 for i in $(seq 1 24); do
  if "$@"; then return 0; fi
  sleep 1
 done
 return 1
}
trap 'dump > diagnostics/refined-search-ui.xml || true; a logcat -d > diagnostics/refined-search-log.txt || true' ERR
tap_wait() {
  local pt
  pt=$(wait_for xy "$1")
  [[ "$pt" =~ ^[0-9]+[[:space:]][0-9]+$ ]] || { echo "Missing coordinates for $1"; exit 1; }
  a shell input tap $pt
}
# The published feature cache is deliberately full-refresh only.
# Reuse the exact successful lookup's coordinates; a duplicate UI dump races
# a changing toolbar and previously produced an empty adb tap.
tap_wait "Refresh EdgeSwitch data"
sleep 2
tap_wait "Search apps & settings"
a shell input text 'settings:%scalibration%soptions'
tap_wait "Calibration options · Edge Test App"
wait_for xy "Exact calibration settings opened" >/dev/null
echo 'PASS: settings-scoped search refreshed a published activity and opened the exact feature, not the parent app.'
# Exercise a genuine Android route when the device advertises it. The action
# must still go through the panel and include the selected app, not an alias
# to the Settings home screen.
verify_app_settings(){
 local action=$1 extra=$2 feature=$3 query=$4 route target
 route=$(a shell cmd package resolve-activity --brief -a "$action" --es "$extra" "$fixture" | tr -d '\r' | tail -1)
 if [[ "$route" != */* || "$route" == android/* ]]; then
   echo "Unavailable Android handler for $action on this fixture; no physical-ROM claim."
   return
 fi
 target=${route%%/*}
 a shell am force-stop "$pkg"
 a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
 tap_wait "Search apps & settings"
 a shell input text "$query"
 tap_wait "Edge Test App · $feature"
 wait_for sh -c "adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F '$target/' >/dev/null"
 echo "PASS: exact app-specific $feature route reached its Android handler ($target)."
}
verify_app_settings android.settings.APP_NOTIFICATION_BUBBLE_SETTINGS android.provider.extra.APP_PACKAGE 'Notification bubbles' 'settings:%sedge%stest%sapp%snotification%sbubbles'
verify_app_settings android.settings.action.APP_USAGE_SETTINGS android.intent.extra.PACKAGE_NAME 'App usage' 'settings:%sedge%stest%sapp%sapp%susage'
