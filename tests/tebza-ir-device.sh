#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p diagnostics
adb install --no-incremental -r build/emulator-app.apk
adb install --no-incremental -r build/emulator-tebza-fixture.apk
adb install --no-incremental -r build/emulator-tebza-probe.apk
adb shell am instrument -w -r za.co.edgeswitch.tebzatest/za.co.edgeswitch.sidebar.TebzaRouteTest | tee diagnostics/tebza-ir.txt
grep -F 'PASS: 100 named remotes, scene, setting' diagnostics/tebza-ir.txt
