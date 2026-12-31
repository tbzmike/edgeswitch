#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 TEST_ACCESSIBILITY_KEEPALIVE=1 TEST_ACCESSIBILITY_TOOLBOX=1 TEST_TOOLBOX_PHASE=configure bash tests/saved-enable-device.sh
for phase in preflight edit remove verify-removed; do
    timeout 90 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r -e accessibilityToolboxPhase "$phase" za.co.edgeswitch.shizukutest/.DirectTest | tee "diagnostics/toolbox-rule-$phase.txt"
done
grep -F 'PASS: confirmed UI accessibility rule persists' diagnostics/toolbox-rule-preflight.txt
grep -F 'PASS: simulated disk commit failure restores previous' diagnostics/toolbox-rule-edit.txt
grep -F 'PASS: actual UI edit confirmed' diagnostics/toolbox-rule-edit.txt
grep -F 'PASS: actual UI remove confirmed' diagnostics/toolbox-rule-remove.txt
grep -F 'PASS: actual accessibility rule removal persisted' diagnostics/toolbox-rule-verify-removed.txt
