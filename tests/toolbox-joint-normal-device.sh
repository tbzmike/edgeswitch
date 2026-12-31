#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 TEST_ACCESSIBILITY_KEEPALIVE=1 TEST_ACCESSIBILITY_TOOLBOX=1 TEST_TOOLBOX_PHASE=configure bash tests/saved-enable-device.sh
# Verify the user-selected exact rule actually survived the test process
# boundary. This read-only instrumentation does not acquire UiAutomation.
timeout 60 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r -e accessibilityToolboxPhase report za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/toolbox-prerun-rule.txt
if ! python3 tests/toolbox-joint-normal-flow.py; then
  # Capture diagnostics before starting this read-only test instrumentation;
  # it deliberately ends the failed application run, never modifies consent.
  timeout 60 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r -e accessibilityToolboxPhase report za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/toolbox-postfailure-rule.txt || true
  exit 1
fi
