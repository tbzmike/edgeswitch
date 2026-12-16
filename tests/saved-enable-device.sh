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
a shell am instrument -w -r za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/saved-enable.txt
grep -F 'PASS: non-root Shizuku enabled and opened the exact disabled app on first use and on the next tap.' diagnostics/saved-enable.txt
