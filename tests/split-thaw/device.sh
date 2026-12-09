#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
[[ $(adb shell id -u | tr -d '\r') == 2000 ]]
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/split-thaw-log.txt || true' EXIT
for apk in emulator-app emulator-fixture emulator-file-handler emulator-window-test shizuku-test; do
    adb install -r --no-incremental "build/$apk.apk"
done
adb shell pm clear za.co.edgeswitch.sidebar
adb shell appops set za.co.edgeswitch.sidebar SYSTEM_ALERT_WINDOW allow
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell pm disable-user --user 0 com.google.android.gms/.setupservices.CoverSheetWelcomeActivity >/dev/null 2>&1 || true
adb shell 'p=$(pm path moe.shizuku.privileged.api); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-start.txt
adb shell am instrument -w -r -e splitThawOnly true za.co.edgeswitch.windowtest/fr.neamar.kiss.freeform.WindowEngineInstrumentation | tee diagnostics/split-thaw-result.txt
grep -Fx 'EdgeSwitch split picker enabled both frozen apps via Shizuku before handoff.' diagnostics/split-thaw-result.txt
grep -qx 'INSTRUMENTATION_CODE: -1' diagnostics/split-thaw-result.txt
