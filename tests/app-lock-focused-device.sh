#!/usr/bin/env bash
# Disposable emulator: tests exact top-resumed identity and a mismatch against real Android.
# Exercises the production parser using the same fixed shell metadata filter as AppLockDetection,
# not the Shizuku transport; that provider needs its own authorized runtime test.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
folder=$(mktemp -d)
trap 'rm -rf "$folder"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$folder" src/main/java/za/co/edgeswitch/sidebar/AppLockFocusedRecord.java tests/AppLockFocusedRecordTest.java
checker(){ java -cp "$folder" za.co.edgeswitch.sidebar.AppLockFocusedRecordTest "$@"; }
checker
adb install -r --no-streaming build/emulator-fixture.apk
adb shell svc power stayon true
adb shell wm dismiss-keyguard
pkg=za.co.edgeswitch.testfixture
for cls in FixtureActivity SecondActivity;do
  adb shell am start -W -n "$pkg/.$cls"
  matched=false
  for attempt in {1..8};do
    if adb shell 'set -o pipefail; /system/bin/dumpsys -t 1 activity activities | /system/bin/toybox grep -E "^[[:space:]]*(mTopResumedActivity|topResumedActivity)[[:space:]]*="' > "$folder/focus.txt" && checker "$pkg" "$pkg.$cls" matched < "$folder/focus.txt";then
      matched=true; break
    fi
    sleep .4
  done
  if [[ "$matched" != true ]]; then echo "FAIL: exact top-resumed fixture activity missing or ambiguous: $cls" >&2; exit 1; fi
  checker com.example.other com.example.other.Activity unmatched < "$folder/focus.txt"
done
echo "PASS: two actual Android focused activities and package mismatch rejected."
