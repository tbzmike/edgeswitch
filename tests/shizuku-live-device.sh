#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
trap 'adb logcat -d -s EdgeRecents UserServiceManager ShizukuServiceStarter ShizukuServer ShizukuUserService ShizukuApplication Shizuku AndroidRuntime > diagnostics/shizuku-log.txt || true' EXIT
app=za.co.edgeswitch.sidebar
manager=moe.shizuku.privileged.api
[[ "$(adb shell id -u | tr -d '\r')" == 2000 ]]
adb install -r --no-incremental build/shizuku-test.apk
if ! adb shell 'p=$(pm path moe.shizuku.privileged.api); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-start.txt; then
  # Older official Shizuku exports start.sh from its home activity.
  adb shell monkey -p "$manager" -c android.intent.category.LAUNCHER 1 >/dev/null
  for _ in {1..20}; do
    adb shell test -r /sdcard/Android/data/moe.shizuku.privileged.api/start.sh && break
    sleep 1
  done
  adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh >> diagnostics/shizuku-start.txt
fi
adb shell am force-stop "$app"
adb shell am start -W -n "$app/.MainActivity"
snapshot(){
  adb shell uiautomator dump /sdcard/shizuku-recent.xml >/dev/null
  adb exec-out cat /sdcard/shizuku-recent.xml > diagnostics/shizuku-ui.xml
}
center(){
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse("diagnostics/shizuku-ui.xml").iter("node"):
    if re.search(sys.argv[1], n.get("text",""), re.I):
        x,y,r,b=map(int,re.findall(r"\d+",n.attrib["bounds"]))
        print((x+r)//2,(y+b)//2)
        break
else: sys.exit(1)
PY
}
opened=false
for _ in {1..12}; do
  snapshot
  if pt=$(center '^Set up Live Recents with Shizuku$'); then
    read -r x y <<< "$pt"; adb shell input tap "$x" "$y"; opened=true; break
  fi
  adb shell input swipe 460 1540 460 1120 350
done
[[ "$opened" == true ]]
verified=false
for _ in {1..25}; do
  snapshot
  if grep -Fq 'Shizuku verified without root.' diagnostics/shizuku-ui.xml; then
    echo 'PASS: EdgeSwitch used ADB-started Shizuku to read live tasks; root was not granted.'
    verified=true
    break
  fi
  if pt=$(center '^(Allow|Allow all the time|Always allow|Allow only this time)$'); then
    read -r x y <<< "$pt"; adb shell input tap "$x" "$y"
  fi
  sleep 1
done
[[ "$verified" == true ]]
tap_text(){
  local pt x y
  for _ in {1..10}; do
    snapshot
    if pt=$(center "$1"); then
      read -r x y <<< "$pt"; adb shell input tap "$x" "$y"; return
    fi
    sleep .4
  done
  echo "Not found: $1" >&2; return 1
}
tap_text '^OK$'
for _ in {1..6}; do
  snapshot
  if center '^Auto Freeze$'; then break; fi
  adb shell input swipe 460 900 460 1490 300
done
tap_text '^Auto Freeze$'
tap_text '^Manage user and system apps$'
tap_text '^Search app or package$'
fixture=za.co.edgeswitch.testfixture
adb shell input text "$fixture"
adb shell input keyevent 4
tap_text '^Edge Test App$'
tap_text '^Freeze$'
tap_text '^Freeze$'
wait_package_state(){
  local flag="$1" expected="$2" state
  for _ in {1..24}; do
    adb shell dumpsys package "$fixture" | tr -d '\r' > "diagnostics/fixture-state-$expected.txt"
    state=$(sed -nE 's/^[[:space:]]*User 0:.*[[:space:]]enabled=([0-4])([[:space:]].*|$)/\1/p' "diagnostics/fixture-state-$expected.txt" | head -1)
    if [[ "$state" == "$expected" ]] && adb shell pm list packages "$flag" --user 0 "$fixture" | tr -d '\r' | grep -Fx "package:$fixture"; then
      echo "Verified per-user Package Manager enabled setting: $state"
      return
    fi
    sleep 1
  done
  snapshot
  echo "Wanted explicit per-user enabled setting $expected; observed $state" >&2
  return 1
}
wait_package_state -d 3
tap_text '^Edge Test App$'
tap_text '^Defrost$'
tap_text '^Defrost$'
wait_package_state -e 1
echo 'PASS: Freezer froze and defrosted the fixture app on the installed EdgeSwitch UI via ADB-started Shizuku.'
