#!/usr/bin/env bash
set -euo pipefail
pkg=za.co.edgeswitch.sidebar
adb install --no-incremental -r "$1"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell cmd appops set "$pkg" SYSTEM_ALERT_WINDOW allow
adb shell am force-stop "$pkg"
adb shell input keyevent KEYCODE_HOME
adb shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
waitfor() {
  for i in $(seq 1 30); do if "$@"; then return 0; fi; sleep 1; done
  return 1
}
panel() { adb shell dumpsys window windows | grep -F 'EdgeSwitch panel' >/dev/null; }
no_panel() { ! panel; }
no_handle() { ! adb shell dumpsys window windows | grep -F 'EdgeSwitch handle' >/dev/null; }
no_service() { ! adb shell dumpsys activity services "$pkg" | grep -F SidebarService >/dev/null; }
ime() { adb shell dumpsys input_method | grep -E 'mInputShown=true|mImeWindowVis=3' >/dev/null; }
waitfor panel
waitfor ime
no_handle
adb shell input keyevent KEYCODE_BACK
sleep 1
if panel; then adb shell input keyevent KEYCODE_BACK; fi
waitfor no_panel
waitfor no_service
echo 'PASS: search opened with keyboard; no handle or service persisted after dismissal'
