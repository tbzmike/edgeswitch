#!/usr/bin/env bash
set -euo pipefail
adb install -r --no-incremental build/emulator-app.apk
adb install -r --no-incremental build/emulator-countdown.apk
adb shell appops set za.co.edgeswitch.sidebar SYSTEM_ALERT_WINDOW allow
adb shell am instrument -w za.co.edgeswitch.freezertest/za.co.edgeswitch.sidebar.CountdownInstrumentation | tee /tmp/es-countdown.log
grep -F 'PASS: real screen off arms; wake cancels; next screen off restarts the entire delay.' /tmp/es-countdown.log
