#!/usr/bin/env bash
set -Eeuo pipefail
pkg=za.co.edgeswitch.sidebar
a(){ timeout 125 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d > diagnostics/description-download.log; a shell dumpsys notification > diagnostics/description-notifications.txt' ERR
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
a shell svc power stayon false
a install --no-incremental -r build/emulator-app.apk
a install --no-incremental -r build/emulator-picker-description.apk
a shell pm clear "$pkg"
a shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS
a shell am instrument -w za.co.edgeswitch.descriptiontest/za.co.edgeswitch.sidebar.PickerDescriptionInstrumentation | tee diagnostics/description-report.txt
grep -F 'PASS: seeded verified offline store description' diagnostics/description-report.txt
a shell am instrument -w za.co.edgeswitch.descriptiontest/za.co.edgeswitch.sidebar.DescriptionDownloadInstrumentation | tee diagnostics/description-service.txt
grep -F 'PASS: all three scopes, minimized and screen-off progress, notification Pause/Resume/Stop, retained results.' diagnostics/description-service.txt
