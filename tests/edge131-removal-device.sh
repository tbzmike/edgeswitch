#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
adb install --no-streaming build/emulator-previous-lock.apk
adb install --no-streaming build/emulator-fixture.apk
adb install --no-streaming build/emulator-lock-removal.apk
adb shell am instrument -w -r -e seed true za.co.edgeswitch.lockremovaltest/za.co.edgeswitch.sidebar.LockRemovalTest|tee diagnostics/seed.txt
grep -F 'PASS: seeded existing enabled App Lock and independent EdgeSwitch setting on 1.0.130.' diagnostics/seed.txt
grep -F 'INSTRUMENTATION_CODE: -1' diagnostics/seed.txt
adb install --no-streaming -r build/emulator-app.apk
adb shell am instrument -w -r za.co.edgeswitch.lockremovaltest/za.co.edgeswitch.sidebar.LockRemovalTest|tee diagnostics/removal.txt
grep -F 'PASS: old App Lock components and implementation absent; previous rule inactive, fixture opens without EdgeSwitch gate, unrelated preference preserved.' diagnostics/removal.txt
grep -F 'INSTRUMENTATION_CODE: -1' diagnostics/removal.txt
