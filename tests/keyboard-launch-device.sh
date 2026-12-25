#!/usr/bin/env bash
set -Eeuo pipefail
mkdir -p diagnostics
trap 'adb shell logcat -d >diagnostics/keyboard-launch.log || true; adb shell dumpsys input_method >diagnostics/input-method.txt || true; adb shell dumpsys window windows >diagnostics/windows.txt || true; adb exec-out screencap -p >diagnostics/screen.png || true' ERR
adb install --no-incremental -r build/emulator-app.apk
adb install --no-incremental -r build/emulator-saved-enable.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am instrument -w -r -e keyboardLaunchTest true za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/keyboard-launch.txt
grep -F 'PASS: actual handle keyboard launch across Full, Compact and Simple.' diagnostics/keyboard-launch.txt
! grep -q 'FAIL:' diagnostics/keyboard-launch.txt
