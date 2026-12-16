#!/usr/bin/env bash
set -Eeuo pipefail
app=build/emulator-app.apk
fixture=build/emulator-fixture.apk
handler=build/emulator-file-handler.apk
case "${SUITE:?}" in
  sidebar-search)
    bash tests/device-smoke.sh "$app" "$fixture"
    bash tests/fuzzy-search-device.sh "$app" "$fixture"
    ;;
  handle)
    bash tests/handle-adjust-device.sh "$app"
    bash tests/handle-wake-device.sh "$app"
    ;;
  routes) bash tests/route-device.sh "$app" "$handler" ;;
  share) bash tests/share-with-device.sh "$app" "$fixture" "$handler" ;;
  files) bash tests/open-with-device.sh "$app" "$fixture" "$handler" ;;
  freezer)
    bash tests/auto-freeze/device.sh "$app" "$fixture" build/emulator-drag-fixture.apk
    bash tests/freezer-system-device.sh "$app"
    ;;
  search) bash tests/fuzzy-search-device.sh "$app" "$fixture" ;;
  wake) bash tests/handle-wake-device.sh "$app" ;;
  archive) bash tests/notification-archive-navigation-device.sh "$app" ;;
  freezer-ui) bash tests/auto-freeze/device.sh "$app" "$fixture" build/emulator-drag-fixture.apk ;;
  descriptions) bash tests/description-download-device.sh ;;
esac
