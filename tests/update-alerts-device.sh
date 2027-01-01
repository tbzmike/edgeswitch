#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
pkg=za.co.edgeswitch.sidebar
probe=za.co.edgeswitch.alerttest/za.co.edgeswitch.sidebar.UpdateAlertDeviceTest
job=$((0x45535543))
mkdir -p diagnostics
trap 'adb logcat -d > diagnostics/update-alerts-logcat.txt || true; adb shell dumpsys jobscheduler > diagnostics/update-alerts-jobs.txt || true' ERR
adb install --no-incremental -r build/emulator-app.apk
adb install --no-incremental -r build/emulator-update-alerts.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if ((api>=33)); then
 adb install --no-incremental -r build/emulator-updater.apk
 adb shell pm revoke "$pkg" android.permission.POST_NOTIFICATIONS || true
 adb shell am instrument -w -e phase blocked "$probe" | tee diagnostics/update-alerts-blocked.txt
 grep -F 'PASS: EdgeSwitch native update alerts blocked' diagnostics/update-alerts-blocked.txt
 adb shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS
fi
adb shell am instrument -w -e phase normal "$probe" | tee diagnostics/update-alerts-normal.txt
grep -F 'PASS: EdgeSwitch native update alerts normal' diagnostics/update-alerts-normal.txt
if ((api>=33)); then
 adb shell am instrument -w -e fixturesOnly yes za.co.edgeswitch.updatertest/.UpdaterTest | tee diagnostics/update-alerts-manual.txt
 grep -F 'EdgeSwitch updater checks passed.' diagnostics/update-alerts-manual.txt
fi
# Check Android's actual persisted job after a real reboot, without reinitializing it.
before=$(adb shell cat /proc/sys/kernel/random/boot_id | tr -d '\r')
adb reboot
timeout 160 adb wait-for-device
for i in $(seq 1 90); do
 after=$(adb shell cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r' || true)
 [[ -n "$after" && "$after" != "$before" && "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]] && break
 sleep 2
done
[[ -n "$after" && "$after" != "$before" && "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
echo "PASS: actual Android reboot boot-ID changed"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am instrument -w -e phase reboot "$probe" | tee diagnostics/update-alerts-reboot.txt
grep -F 'PASS: EdgeSwitch native update alerts reboot' diagnostics/update-alerts-reboot.txt
# Force a run only in this disposable offline emulator to prove the job itself
# respects absent network even if a scheduler test command bypasses constraints.
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
sleep 3
adb shell cmd jobscheduler run -f "$pkg" "$job" || true
sleep 1
adb shell am instrument -w -e phase offline "$probe" | tee diagnostics/update-alerts-offline.txt
grep -F 'PASS: EdgeSwitch native update alerts offline' diagnostics/update-alerts-offline.txt
if ((api>=33)); then adb shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS; fi
# The emulator/instrumentation on API34 can lose its notification grant after reboot.
# Production intentionally refuses invisible automatic downloads when denied.
adb shell am instrument -w -e phase auto-offline "$probe" | tee diagnostics/update-alerts-auto-offline.txt
grep -F 'PASS: EdgeSwitch native update alerts auto-offline' diagnostics/update-alerts-auto-offline.txt
adb shell cmd connectivity airplane-mode disable
adb shell svc wifi enable
adb shell svc data enable
