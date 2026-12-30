#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/auto-update-log.txt || true; adb shell dumpsys jobscheduler > diagnostics/auto-update-jobs.txt || true' EXIT
adb install -r --no-incremental build/emulator-app.apk
adb install -r --no-incremental build/emulator-update-alerts.apk
adb shell pm grant za.co.edgeswitch.sidebar android.permission.POST_NOTIFICATIONS
adb shell svc wifi enable
adb shell am instrument -w -e phase auto-run za.co.edgeswitch.alerttest/za.co.edgeswitch.sidebar.UpdateAlertDeviceTest | tee diagnostics/real-auto-transfer.txt
grep -F "PASS: EdgeSwitch native update alerts auto-run" diagnostics/real-auto-transfer.txt
grep -F "Real automatic official HTTPS APK bytes downloaded and checksum matched" diagnostics/real-auto-transfer.txt
