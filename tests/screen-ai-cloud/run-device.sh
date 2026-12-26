#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/logcat.txt || true' EXIT
adb install -r build/emulator-app.apk
adb install -r build/screen-ai-cloud-mock-test.apk
adb shell am instrument -w -r za.co.edgeswitch.screenaicloudtest/za.co.edgeswitch.sidebar.CloudMockTest | tee diagnostics/cloud-mock.txt
grep -F 'PASS: Screen AI exact mocked session and all text modes, consent/history, response validation, cancellation, templates/import, private flashcards, optional screenshots, retained popup session and account-free public UI. No HTTP or provider calls.' diagnostics/cloud-mock.txt
grep -F 'INSTRUMENTATION_CODE: -1' diagnostics/cloud-mock.txt
! grep -F 'FAIL:' diagnostics/cloud-mock.txt
