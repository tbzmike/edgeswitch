#!/usr/bin/env bash
set -Eeuo pipefail
apk=dist/EdgeSwitch-1.0.102.apk
sha=$(sha256sum "$apk" | awk '{print $1}')
mkdir -p diagnostics
trap 'adb logcat -d -s AndroidRuntime:E PackageInstaller:W >diagnostics/signed-upgrade-errors.txt || true' ERR
adb install --no-streaming build/previous.apk
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=215 '
adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
# Use Android PackageInstaller's real replacement transaction, not a fresh install.
adb push "$apk" /data/local/tmp/edgeswitch-new.apk
adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$sha"
size=$(stat -c%s "$apk")
session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
test -n "$session"
adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
adb shell pm install-commit "$session" | grep Success
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=216 '
installed=$(adb shell pm path za.co.edgeswitch.sidebar | head -1 | tr -d '\r')
adb shell sha256sum "${installed#package:}" | grep -F "$sha"
echo 'PASS exact original-signed 1.0.101 -> 1.0.102 replacement and installed APK hash.'
for i in $(seq 1 30);do
 adb shell dumpsys jobscheduler > diagnostics/update-upgrade-jobs.txt
 if grep -F 'za.co.edgeswitch.sidebar.UpdateCheckJob' diagnostics/update-upgrade-jobs.txt;then
  echo 'PASS background update checks preserved after real signed upgrade.'
  exit 0
 fi
 sleep 1
done
echo 'FAIL no scheduled update check after signed upgrade'
exit 1
