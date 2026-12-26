#!/usr/bin/env bash
set -euo pipefail
adb install -r build/emulator-app.apk
adb install -r build/emulator-updater.apk
adb shell pm grant za.co.edgeswitch.sidebar android.permission.POST_NOTIFICATIONS
adb shell appops set za.co.edgeswitch.sidebar MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p /sdcard/Download
adb push build/previous.apk /sdcard/Download/edgeswitch-updater-fixture.apk
mkdir -p diagnostics
adb shell am instrument -w -e transfer yes -e expectedPublic 1.0.80 za.co.edgeswitch.updatertest/.UpdaterTest | tee diagnostics/update-download.txt
grep -F 'PASS: true notification Pause, Resume and Stop controls' diagnostics/update-download.txt
grep -F 'PASS: damaged downloaded APK failed SHA-256' diagnostics/update-download.txt
grep -F 'PASS: byte-exact resumed public APK passed SHA-256 but refused downgrade' diagnostics/update-download.txt
grep -F 'EdgeSwitch updater checks passed.' diagnostics/update-download.txt
! grep -q '^FAIL:' diagnostics/update-download.txt
