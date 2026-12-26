#!/usr/bin/env bash
set -euo pipefail
adb install -r build/emulator-app.apk
adb install -r build/emulator-updater.apk
adb shell pm grant za.co.edgeswitch.sidebar android.permission.POST_NOTIFICATIONS
adb shell appops set za.co.edgeswitch.sidebar MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p /sdcard/Download
# The downgrade transfer fixture is pinned to 1.0.79, independently of the
# direct upgrade baseline (which is now 1.0.83).
curl -fLsS --retry 2 https://github.com/tbzmike/edgeswitch/releases/download/v1.0.79/EdgeSwitch-1.0.79.apk -o build/updater-transfer-fixture.apk
echo '6152f4323a7018a7270c4361cbb1ca9461090d6e79e274d45179d90694431bdd  build/updater-transfer-fixture.apk' | sha256sum -c
adb push build/updater-transfer-fixture.apk /sdcard/Download/edgeswitch-updater-fixture.apk
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/update-download-logcat.txt || true; adb shell dumpsys notification > diagnostics/update-download-notifications.txt || true' ERR
adb shell am instrument -w -e transfer yes -e expectedPublic 1.0.83 za.co.edgeswitch.updatertest/.UpdaterTest | tee diagnostics/update-download.txt
grep -F 'PASS: true notification Pause, Resume and Stop controls' diagnostics/update-download.txt
grep -F 'PASS: damaged downloaded APK failed SHA-256' diagnostics/update-download.txt
grep -F 'PASS: byte-exact resumed public APK passed SHA-256 but refused downgrade' diagnostics/update-download.txt
grep -F 'EdgeSwitch updater checks passed.' diagnostics/update-download.txt
! grep -q '^FAIL:' diagnostics/update-download.txt
