#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
adb install --no-incremental -r build/emulator-app.apk
adb install --no-incremental -r build/emulator-tebza-fixture.apk
adb install --no-incremental -r build/emulator-tebza-probe.apk
trap 'adb logcat -d > diagnostics/tebza-logcat.txt || true; adb shell dumpsys activity activities > diagnostics/tebza-activities.txt || true' ERR
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
timeout 180 adb shell am instrument -w -r za.co.edgeswitch.tebzatest/za.co.edgeswitch.sidebar.TebzaRouteTest | tee diagnostics/tebza-ir.txt
grep -F 'PASS: 100 named IR remotes, Android TV, scene, setting' diagnostics/tebza-ir.txt
