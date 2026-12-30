#!/usr/bin/env bash
set -Eeuo pipefail
case "${GROUP:?Set verification group}" in
    chooser-34) WINDOW_NATIVE=0 bash tests/chooser-windows/device.sh ;;
    chooser-36) WINDOW_NATIVE=1 bash tests/chooser-windows/device.sh ;;
    share-*) bash tests/share-with-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk ;;
    open-*) bash tests/open-with-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk ;;
    *) exit 2 ;;
esac
