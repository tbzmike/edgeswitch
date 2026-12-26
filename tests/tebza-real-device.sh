#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/tebza-real-logcat.txt || true; adb shell dumpsys activity activities > diagnostics/tebza-real-activities.txt || true' ERR
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install --no-incremental -r build/emulator-tebza-real.apk
adb install --no-incremental -r build/emulator-tebza-producer.apk
timeout 120 adb shell am instrument -w -r za.co.edgeswitch.tebza.producer/za.co.edgeswitch.tebza.producer.SeedTest | tee diagnostics/tebza-real-producer.txt
grep -F 'PASS: actual public remote application saved 100 IR remotes and named Android TV' diagnostics/tebza-real-producer.txt
adb shell am force-stop za.co.tbzmike.pulseir
adb install --no-incremental -r build/emulator-app.apk
adb install --no-incremental -r build/emulator-tebza-probe.apk
timeout 180 adb shell am instrument -w -r -e real yes za.co.edgeswitch.tebzatest/za.co.edgeswitch.sidebar.TebzaRouteTest | tee diagnostics/tebza-real-edge.txt
grep -F 'PASS: actual public remote APK saved 100 named IR remotes and Android TV' diagnostics/tebza-real-edge.txt
