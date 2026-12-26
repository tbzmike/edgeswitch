#!/usr/bin/env bash
set -euo pipefail
apk=dist/EdgeSwitch-1.0.80.apk
sha=$(sha256sum "$apk" | awk '{print $1}')
adb install --no-streaming build/previous76.apk
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=190 '
adb push "$apk" /data/local/tmp/edgeswitch-new.apk
adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$sha"
size=$(stat -c%s "$apk")
session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
test -n "$session"
adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
adb shell pm install-commit "$session" | grep Success
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=194 '
echo "PASS: original-signed 1.0.76 upgraded to exact signed 1.0.80 through Android PackageInstaller session."
