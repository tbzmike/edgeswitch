#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/idle-release-logcat.txt || true' EXIT
adb install -r --no-incremental build/emulator-app.apk
adb install -r --no-incremental build/emulator-panel-entrance.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell appops set za.co.edgeswitch.sidebar SYSTEM_ALERT_WINDOW allow
adb shell am instrument -w za.co.edgeswitch.entrancetest/za.co.edgeswitch.sidebar.SidebarIdleInstrumentation | tee diagnostics/sidebar-idle.txt
grep -F 'PASS: sidebar sleeps and releases caches after any power source is removed' diagnostics/sidebar-idle.txt
adb uninstall za.co.edgeswitch.entrancetest
adb uninstall za.co.edgeswitch.sidebar
bash tests/handle-adjust-device.sh dist/EdgeSwitch-1.0.18.apk
