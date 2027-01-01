#!/usr/bin/env bash
# Run the existing complete regression list in independent emulator groups.
# A failed case still marks its group failed; every case is run.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
status=0
run() {
    local log="$1"; shift
    bash "$@" 2>&1 | tee "diagnostics/$log.txt" || status=1
}
case "${1:?Select files, navigation, windows, or freezer}" in
    files)
        run file-favorites tests/file-favorites-device.sh build/emulator-app.apk build/emulator-fixture.apk
        run files tests/files-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk
        ;;
    navigation)
        run app-pairs tests/app-pairs-device.sh build/emulator-app.apk build/emulator-fixture.apk
        run archive-floating tests/notification-archive-navigation-device.sh build/emulator-app.apk
        run app-usage tests/app-usage-device.sh build/emulator-app.apk build/emulator-fixture.apk
        run fuzzy-search tests/fuzzy-search-device.sh build/emulator-app.apk build/emulator-fixture.apk
        run search-tags tests/search-tags-device.sh build/emulator-app.apk build/emulator-fixture.apk
        ;;
    windows)
        run sidebar-resize tests/sidebar-resize-device.sh build/emulator-app.apk
        run live-windows tests/window-engine/device.sh
        run device-smoke tests/device-smoke.sh build/emulator-app.apk build/emulator-fixture.apk
        run input-device-smoke tests/input-device-smoke.sh build/emulator-app.apk build/emulator-fixture.apk
        run keyboard-layout tests/keyboard-layout-device.sh build/emulator-app.apk build/emulator-fixture.apk
        ;;
    freezer)
        run freezer-system tests/freezer-system-device.sh build/emulator-app.apk build/emulator-fixture.apk
        run share-with tests/share-with-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk
        run app-inventory tests/app-inventory-device.sh
        ;;
    *) echo 'Unknown regression group'; exit 2;;
esac
exit "$status"
