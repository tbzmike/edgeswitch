#!/usr/bin/env bash
set -euo pipefail
cd app
case "$VER" in
77)
  bash tests/search-tags-device.sh release-inputs/77.apk build/emulator-fixture.apk
  bash tests/panel-personalization-device.sh release-inputs/77.apk build/emulator-fixture.apk ;;
78)
  timeout 30 adb install -r --no-incremental release-inputs/77.apk
  timeout 30 adb install -r --no-incremental release-inputs/78.apk
  timeout 20 adb shell dumpsys package za.co.edgeswitch.sidebar > release-inputs/upgrade.txt
  grep -F 'versionName=0.1.78' release-inputs/upgrade.txt
  grep -F 'versionCode=87' release-inputs/upgrade.txt
  bash tests/recent-launch-time-device.sh release-inputs/78.apk build/emulator-fixture.apk ;;
*) exit 1 ;;
esac
