#!/usr/bin/env bash
set -euo pipefail
adb install --no-streaming build/emulator-update-baseline.apk
adb install --no-streaming build/emulator-update-installer-test.apk
adb shell pm grant za.co.edgeswitch.sidebar android.permission.POST_NOTIFICATIONS
adb shell appops set za.co.edgeswitch.sidebar MANAGE_EXTERNAL_STORAGE allow
adb shell appops set za.co.edgeswitch.sidebar REQUEST_INSTALL_PACKAGES allow
adb shell mkdir -p /sdcard/Download
adb push build/emulator-update-target.apk /sdcard/Download/edgeswitch-install-target.apk
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/update-installer-logcat.txt || true; adb shell dumpsys package za.co.edgeswitch.sidebar > diagnostics/update-installer-package.txt || true; adb shell dumpsys activity activities > diagnostics/update-installer-activities.txt || true' ERR
# Actual successful update terminates the target process/instrumentation, as Android intends.
adb shell am instrument -w za.co.edgeswitch.updaterinstalltest/za.co.edgeswitch.updatertest.InstallTest | tee diagnostics/update-installer.txt || true
grep -F 'PASS: actual scheduled verifier moved exact complete partial into verified cache; no install started.' diagnostics/update-installer.txt
grep -F 'PASS: Android displayed installation confirmation after verified in-app installer.' diagnostics/update-installer.txt
for _ in $(seq 1 45); do
    if adb shell dumpsys package za.co.edgeswitch.sidebar | grep -q 'versionCode=213 '; then break; fi
    sleep 2
done
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=213 '
adb shell am instrument -w -e verify yes za.co.edgeswitch.updaterinstalltest/za.co.edgeswitch.updatertest.InstallTest | tee -a diagnostics/update-installer.txt
grep -F 'PASS: installation completed to version 213 and existing app data survived.' diagnostics/update-installer.txt
! grep -q '^FAIL:' diagnostics/update-installer.txt
