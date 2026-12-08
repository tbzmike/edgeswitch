#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
package=za.co.edgeswitch.testfixture
adb install -r --no-incremental build/emulator-fixture.apk
mkdir -p diagnostics/live-recents
javac -d diagnostics/live-recents src/main/java/za/co/edgeswitch/sidebar/RecentTaskState.java tests/RecentTaskStateTest.java
snapshot(){
  local phase="$1" state="$2"
  for _ in {1..15}; do
    adb shell "set -o pipefail; /system/bin/dumpsys -t 2 activity -a activities | /system/bin/toybox grep -E '(^ACTIVITY MANAGER ACTIVITIES|^[[:space:]]+(packageName=.* processName=|launchedFromUid=.* userId=|app=|state=|mVisibleRequested=))'" \
        > "diagnostics/$phase.txt"
    if java -cp diagnostics/live-recents za.co.edgeswitch.sidebar.RecentTaskStateTest "diagnostics/$phase.txt" "$state" > "diagnostics/$phase-result.txt" 2>&1; then
      cat "diagnostics/$phase-result.txt"
      return
    fi
    sleep 1
  done
  cat "diagnostics/$phase-result.txt"
  return 1
}
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am start -W -n "$package/.FixtureActivity"
sleep 1
snapshot foreground 2
adb shell input keyevent KEYCODE_HOME
sleep 2
snapshot minimized 1
adb shell am force-stop "$package"
sleep 1
snapshot killed 0
adb shell am start-foreground-service -n "$package/.FixtureBackgroundService"
sleep 1
for _ in {1..12}; do
  adb shell pidof "$package" && break
  sleep 1
done
adb shell pidof "$package"
snapshot service-only 0
echo 'PASS: real Android 16 user activity remains marked after Home; killing it drops the mark, and a service-only wake does not restore it.'
adb install -r --no-incremental build/emulator-app.apk
app=za.co.edgeswitch.sidebar
adb shell am start -W -n "$app/.MainActivity"
locate(){
    adb shell uiautomator dump /sdcard/es-toggle.xml >/dev/null
    adb exec-out cat /sdcard/es-toggle.xml | python3 -c '
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse(sys.stdin).iter("node"):
    if n.get("text")=="Live Recents":
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        print((x+r)//2,(y+b)//2,n.get("checked"))
        break
else: sys.exit(1)
'
}
find_switch(){
    for _ in {1..7}; do
        if locate; then return; fi
        adb shell input swipe 460 1530 460 930 350
    done
    return 1
}
read -r x y on <<< "$(find_switch)"
[[ "$on" == "true" ]]
adb shell input tap "$x" "$y"
read -r x y on <<< "$(locate)"
[[ "$on" == "false" ]]
adb shell am force-stop "$app"
adb shell am start -W -n "$app/.MainActivity"
read -r x y on <<< "$(find_switch)"
[[ "$on" == "false" ]]
adb shell input tap "$x" "$y"
read -r x y on <<< "$(locate)"
[[ "$on" == "true" ]]
echo 'PASS: Live Recents defaults on, can be disabled, persists across restart, and can be re-enabled.'
visible=false
for _ in {1..6}; do
    adb shell uiautomator dump /sdcard/es-toggle.xml >/dev/null
    adb exec-out cat /sdcard/es-toggle.xml > diagnostics/root-check-ui.xml
    if grep -F 'Check Live Recents root access' diagnostics/root-check-ui.xml >/dev/null; then
        visible=true
        break
    fi
    adb shell input swipe 460 1540 460 1110 350
done
[[ "$visible" == true ]]
echo 'PASS: the dedicated Live Recents root check is discoverable in Settings.'
