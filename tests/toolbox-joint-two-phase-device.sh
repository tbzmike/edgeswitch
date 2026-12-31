#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 60 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 TEST_ACCESSIBILITY_KEEPALIVE=1 TEST_ACCESSIBILITY_TOOLBOX=1 TEST_TOOLBOX_PHASE=search bash tests/saved-enable-device.sh
python3 tests/toolbox-joint-region-device.py search
# The first instrument is gone and the user-consented settings/shortcut
# history remain. Reset only the disposable unrelated basic test fixture.
a shell pm disable-user --user 0 za.co.edgeswitch.testfixture
timeout 720 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r -e embeddedEngineTest true -e accessibilityKeepAliveTest true -e accessibilityToolboxTest true -e accessibilityToolboxPhase recents za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/toolbox-recents-instrument.txt
grep -F 'PASS: actual Toolbox timed revoke and exact frozen Recents rebind/target; shell result verification next.' diagnostics/toolbox-recents-instrument.txt
python3 tests/toolbox-joint-region-device.py recents
echo 'PASS: exact unchanged Toolbox and EdgeSwitch joint actual search and timed revoke/Recents capture verified.'
