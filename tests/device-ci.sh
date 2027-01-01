#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
status=0
bash tests/file-favorites-device.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/file-favorites.txt || status=1
bash tests/app-pairs-device.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/app-pairs.txt || status=1
bash tests/notification-archive-navigation-device.sh build/emulator-app.apk 2>&1 | tee diagnostics/archive-floating.txt || status=1
bash tests/files-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk 2>&1 | tee diagnostics/files.txt || status=1
bash tests/app-usage-device.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/app-usage.txt || status=1
bash tests/fuzzy-search-device.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/fuzzy-search.txt || status=1
bash tests/search-tags-device.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/search-tags.txt || status=1
bash tests/sidebar-resize-device.sh build/emulator-app.apk 2>&1 | tee diagnostics/sidebar-resize.txt || status=1
if ! bash tests/window-engine/device.sh 2>&1 | tee diagnostics/live-windows.txt; then
    status=1
    timeout 15 adb logcat -d > diagnostics/logcat.txt || true
    timeout 15 adb shell dumpsys activity activities > diagnostics/activities.txt || true
    timeout 15 adb shell dumpsys window windows > diagnostics/windows.txt || true
fi
bash tests/device-smoke.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/device-smoke.txt || status=1
bash tests/input-device-smoke.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/input-device-smoke.txt || status=1
bash tests/keyboard-layout-device.sh build/emulator-app.apk build/emulator-fixture.apk 2>&1 | tee diagnostics/keyboard-layout.txt || status=1
bash tests/freezer-system-device.sh build/emulator-app.apk 2>&1 | tee diagnostics/freezer-system.txt || status=1
bash tests/share-with-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk 2>&1 | tee diagnostics/share-with.txt || status=1
bash tests/app-inventory-device.sh 2>&1 | tee diagnostics/app-inventory.txt || status=1
exit "$status"
