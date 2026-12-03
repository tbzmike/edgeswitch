#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
status=0
if ! bash tests/window-engine/device.sh 2>&1 | tee diagnostics/live-windows.txt; then
    status=1
    timeout 15 adb logcat -d > diagnostics/logcat.txt || true
    timeout 15 adb shell dumpsys activity activities > diagnostics/activities.txt || true
    timeout 15 adb shell dumpsys window windows > diagnostics/windows.txt || true
fi
bash tests/device-smoke.sh build/emulator-app.apk build/emulator-fixture.apk || status=1
bash tests/input-device-smoke.sh build/emulator-app.apk build/emulator-fixture.apk || status=1
exit "$status"
