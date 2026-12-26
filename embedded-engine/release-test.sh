#!/usr/bin/env bash
set -Eeuo pipefail
case "$1" in
  embedded-publisher-14|embedded-publisher-16|external-publisher-16)
    TEST_PUBLISHER_SHORTCUT=1 bash tests/saved-enable-device.sh
    grep -F 'PASS: unpinned published exact exported shortcut, mode 0 frozen=false' diagnostics/saved-enable.txt
    grep -F 'PASS: unpinned published exact exported shortcut, mode 1 frozen=true' diagnostics/saved-enable.txt
    grep -F 'PASS: unpinned published exact exported shortcut, mode 2 frozen=true' diagnostics/saved-enable.txt
    grep -F 'PASS: actual publisher catalog deduplicates labels and omits app-home aliases and unauthorized private metadata.' diagnostics/saved-enable.txt
    grep -F 'PASS: actual failed exact shortcut and duplicate alias remain hidden after revalidation refresh.' diagnostics/saved-enable.txt
    grep -F 'PASS: public publisher shortcuts open exact activity in all modes; Android private shortcut permission remains enforced.' diagnostics/saved-enable.txt ;;
  embedded-private-publisher-16)
    TEST_APP_SHORTCUTS=1 bash tests/saved-enable-device.sh ;;
  embedded-root-publisher-16)
    TEST_ROOT_ENGINE=1 TEST_PUBLISHER_SHORTCUT=1 bash tests/saved-enable-device.sh
    grep -F 'PASS: unpinned published exact exported shortcut, mode 0 frozen=false' diagnostics/saved-enable.txt
    grep -F 'PASS: unpinned published exact exported shortcut, mode 1 frozen=true' diagnostics/saved-enable.txt
    grep -F 'PASS: unpinned published exact exported shortcut, mode 2 frozen=true' diagnostics/saved-enable.txt
    grep -F 'PASS: actual publisher catalog deduplicates labels and omits app-home aliases and unauthorized private metadata.' diagnostics/saved-enable.txt
    grep -F 'PASS: actual failed exact shortcut and duplicate alias remain hidden after revalidation refresh.' diagnostics/saved-enable.txt
    grep -F 'PASS: public publisher shortcuts open exact activity in all modes; Android private shortcut permission remains enforced.' diagnostics/saved-enable.txt ;;
  embedded-large-freezer)
    TEST_FREEZER_MANY_APPS=1 bash tests/saved-enable-device.sh ;;
  embedded-freezer14|external-freezer14|embedded-freezer16)
    TEST_FREEZE_RELIABILITY=1 TEST_FREEZE_PAUSE=1 TEST_USE_ONCE=1 bash tests/saved-enable-device.sh
    if [[ "$1" == embedded-freezer16 ]]; then bash tests/freezer-undo-device.sh; fi ;;
  embedded-root-freezer)
    TEST_ROOT_ENGINE=1 TEST_FREEZE_RELIABILITY=1 TEST_FREEZE_PAUSE=1 TEST_USE_ONCE=1 bash tests/saved-enable-device.sh ;;
  dhizuku|dhizuku-14)
    bash tests/dhizuku-device.sh dist/EdgeSwitch-1.0.82.apk build/previous.apk ;;
  embedded-cards|external-cards)
    TEST_THREE_PANEL_MODES=1 TEST_CARD_RUNNING=1 TEST_FLOATING_CARDS=1 bash tests/saved-enable-device.sh ;;
  embedded-features|external-features)
    TEST_SWIPE_UP=1 TEST_PINNED_FOLDERS=1 TEST_HANDLE_SWIPE=1 TEST_BARCODE_SCANNER=1 TEST_RULE_CONFLICTS=1 TEST_FREEZE_PAUSE=1 TEST_SMART_FEATURES=1 TEST_BATTERY_OPTIMIZATION=1 TEST_AUTO_SITE=1 TEST_HANDOFF_RULES=1 TEST_DEFAULT_BROWSER_HANDOFF=1 bash tests/saved-enable-device.sh
    if [[ "$1" == external-features ]]; then
      bash tests/panel-notifications-device.sh
      bash tests/handle-hidden-apps-device.sh build/emulator-app.apk build/emulator-fixture.apk
    fi ;;
  updater)
    bash tests/update-download-device.sh ;;
  legacy)
    python3 embedded-engine/smoke.py dist/EdgeSwitch-1.0.82.apk dist/EdgeSwitch-Compatibility-1.0.82.apk build/LegacyClient-debug.apk --release ;;
  service-upgrade)
    python3 embedded-engine/start-methods.py upgrade dist/EdgeSwitch-1.0.82.apk build/LegacyClient-debug.apk build/upstream --release ;;
  wireless|root)
    python3 embedded-engine/start-methods.py "$1" dist/EdgeSwitch-1.0.82.apk build/LegacyClient-debug.apk build/upstream --release ;;
  setup)
    bash tests/getting-started-device.sh build/previous.apk dist/EdgeSwitch-1.0.82.apk build/emulator-app.apk
    bash tests/sidebar-stop-admin-device.sh
    bash tests/sidebar-widgets/device.sh ;;
  recovery)
    adb install --no-incremental -r build/shizuku-next.apk
    TEST_GENERIC_WATCHDOG=1 bash tests/honor-recovery-device.sh
    bash tests/honor-recovery-device.sh
    bash tests/start-home-device.sh ;;
  maintenance)
    bash tests/google-cache-device.sh
    if adb shell pidof za.co.edgeswitch.sidebar:engine || adb shell pidof edgeswitch_engine_server; then
      echo "Built-in engine unexpectedly active during independent root maintenance";exit 1
    fi ;;
  *) echo "Unexpected test group: $1"; exit 1 ;;
esac
