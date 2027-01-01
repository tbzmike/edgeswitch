#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
status=0
adb install -r --no-incremental build/emulator-app.apk
adb install -r --no-incremental build/emulator-file-handler.apk
adb install -r --no-incremental build/emulator-fixture.apk
bash tests/app-inventory-device.sh 2>&1 | tee diagnostics/app-inventory.txt || status=1
bash tests/freezer-system-device.sh build/emulator-app.apk 2>&1 | tee diagnostics/freezer-system.txt || status=1
bash tests/share-with-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk 2>&1 | tee diagnostics/share-with.txt || status=1
exit "$status"
