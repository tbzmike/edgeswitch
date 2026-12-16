#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 200 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d > diagnostics/saved-enable.log' ERR
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
for apk in emulator-app emulator-fixture emulator-saved-enable shizuku-next; do
    a install --no-incremental -r "build/$apk.apk"
done
[[ "$(a shell id -u | tr -d '\r')" == 2000 ]]
a shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-start.txt
a shell pm disable-user --user 0 za.co.edgeswitch.testfixture
instrument_args=()
if [[ ${AUDIT_FREEZER:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-drag-fixture.apk
    a shell svc power stayon false
    instrument_args=(-e auditFreezer true)
fi
a shell am instrument -w -r "${instrument_args[@]}" za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/saved-enable.txt
if [[ ${AUDIT_FREEZER:-0} == 1 ]]; then
    grep -F 'PASS: Auto Freeze froze the selected app after the notification was dismissed.' diagnostics/saved-enable.txt
fi
grep -F 'PASS: non-root Shizuku enabled and opened the exact disabled app on first use and on the next tap.' diagnostics/saved-enable.txt
