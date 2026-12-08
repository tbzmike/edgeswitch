#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
package=za.co.edgeswitch.testfixture
adb install -r --no-incremental build/emulator-fixture.apk
mkdir -p diagnostics/live-recents
javac -d diagnostics/live-recents src/main/java/za/co/edgeswitch/sidebar/RecentTaskState.java tests/RecentTaskStateTest.java
snapshot(){
  local phase="$1" state="$2"
  adb shell "set -o pipefail; /system/bin/dumpsys -t 1 activity -a activities | /system/bin/toybox grep -E '(^ACTIVITY MANAGER ACTIVITIES|^[[:space:]]+\*?[[:space:]]*Hist #|^[[:space:]]+(app=|state=|mVisibleRequested=))'" \
      > "diagnostics/$phase.txt"
  java -cp diagnostics/live-recents za.co.edgeswitch.sidebar.RecentTaskStateTest "diagnostics/$phase.txt" "$state"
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
adb shell pidof "$package"
snapshot service-only 0
echo 'PASS: real Android 16 user activity remains marked after Home; killing it drops the mark, and a service-only wake does not restore it.'
