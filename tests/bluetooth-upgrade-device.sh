#!/usr/bin/env bash
set -euo pipefail
apk=dist/EdgeSwitch-1.0.97.apk
sha=$(sha256sum "$apk" | awk '{print $1}')
adb install --no-streaming build/previous.apk
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=210 '
# Start previously installed app before updating, as on the user's device.
adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
adb push "$apk" /data/local/tmp/edgeswitch-new.apk
adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$sha"
size=$(stat -c%s "$apk")
session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
test -n "$session"
adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
adb shell pm install-commit "$session" | grep Success
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=211 '
echo "PASS: original-signed 1.0.96 upgraded to exact signed 1.0.97 through Android PackageInstaller session."
# Observe package-replaced receiver scheduled the new opt-out-capable check.
mkdir -p diagnostics
for i in $(seq 1 30); do
 adb shell dumpsys jobscheduler > diagnostics/update-upgrade-jobs.txt
 if grep -F 'za.co.edgeswitch.sidebar.UpdateCheckJob' diagnostics/update-upgrade-jobs.txt; then
   echo 'PASS: background update check scheduled after real signed package replacement.'
   exit 0
 fi
 sleep 1
done
echo 'FAIL: no scheduled update check after an original-signed upgrade'
exit 1
