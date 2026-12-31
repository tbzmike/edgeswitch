#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 TEST_ACCESSIBILITY_KEEPALIVE=1 TEST_ACCESSIBILITY_TOOLBOX=1 TEST_TOOLBOX_PHASE=configure bash tests/saved-enable-device.sh
# Assert actual confirmed UI save survived a fresh Android process.
timeout 60 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r -e accessibilityToolboxPhase preflight za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/toolbox-prerun-rule.txt
grep -F 'PASS: confirmed UI accessibility rule persists' diagnostics/toolbox-prerun-rule.txt
if ! python3 tests/toolbox-joint-directtext-flow.py; then
  # Capture diagnostics before starting this read-only test instrumentation;
  # it deliberately ends the failed application run, never modifies consent.
  timeout 60 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r -e accessibilityToolboxPhase report za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/toolbox-postfailure-rule.txt || true
  exit 1
fi

# Real editor edit and removal, each followed immediately by new process creation.
for phase in edit remove verify-removed; do
  timeout 90 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r -e accessibilityToolboxPhase "$phase" za.co.edgeswitch.shizukutest/.DirectTest | tee "diagnostics/toolbox-rule-$phase.txt"
done
grep -F 'PASS: actual UI edit confirmed' diagnostics/toolbox-rule-edit.txt
grep -F 'PASS: actual UI remove confirmed' diagnostics/toolbox-rule-remove.txt
grep -F 'PASS: actual accessibility rule removal persisted' diagnostics/toolbox-rule-verify-removed.txt
