#!/usr/bin/env bash
set -Eeuo pipefail
case "${GROUP:?Set verification group}" in
    chooser-34) WINDOW_NATIVE=0 bash tests/chooser-windows/device.sh ;;
    chooser-36) WINDOW_NATIVE=1 bash tests/chooser-windows/device.sh ;;
    same-target-36) WINDOW_NATIVE=1 WINDOW_CASE=same-target bash tests/chooser-windows/device.sh ;;
    split-36) WINDOW_NATIVE=1 WINDOW_CASE=split bash tests/chooser-windows/device.sh ;;
    frozen-split-36) WINDOW_NATIVE=1 WINDOW_CASE=frozen-split bash tests/chooser-windows/device.sh ;;
    popup-file-36) WINDOW_NATIVE=1 WINDOW_CASE=popup-file bash tests/chooser-windows/device.sh ;;
    popup-share-36) WINDOW_NATIVE=1 WINDOW_CASE=popup-share bash tests/chooser-windows/device.sh ;;
    share-*) bash tests/share-with-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk ;;
    open-*) bash tests/open-with-device.sh build/emulator-app.apk build/emulator-fixture.apk build/emulator-file-handler.apk ;;
    *) exit 2 ;;
esac
