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
# Android 11 force-stops the target after instrumentation, cancelling its
# persisted jobs. Schedule again through the normal app entry point and
# inspect the system job directly before any subsequent instrumentation.
assert_job() {
  adb shell dumpsys jobscheduler > diagnostics/update-alerts-jobs-$1.txt
  grep -E "($pkg/\.UpdateCheckJob|$pkg/$pkg\.UpdateCheckJob)" diagnostics/update-alerts-jobs-$1.txt && adb shell cmd jobscheduler get-job-state "$pkg" "$job"
}
adb shell am start -n "$pkg/.MainActivity"
for _ in $(seq 1 30); do
  if assert_job preboot; then break; fi
  sleep 1
done
assert_job preboot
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
for _ in $(seq 1 30); do
  if assert_job postboot; then break; fi
  sleep 1
done
assert_job postboot
echo "PASS: OS persisted native update job before any post-reboot instrumentation"
adb shell am instrument -w -e phase reboot "$probe" | tee diagnostics/update-alerts-reboot.txt
grep -F 'PASS: EdgeSwitch native update alerts reboot' diagnostics/update-alerts-reboot.txt
# Re-arm via the regular app launch after Android 11 instrumentation stops it.
adb shell am start -n "$pkg/.MainActivity"
for _ in $(seq 1 30); do
  if assert_job preoffline; then break; fi
  sleep 1
done
assert_job preoffline
# Force a run only in this disposable offline emulator to prove the job itself
# respects absent network even if a scheduler test command bypasses constraints.
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
sleep 3
adb shell cmd jobscheduler run -f "$pkg" "$job"
sleep 1
assert_job offline
adb shell am instrument -w -e phase offline "$probe" | tee diagnostics/update-alerts-offline.txt
grep -F 'PASS: EdgeSwitch native update alerts offline' diagnostics/update-alerts-offline.txt
adb shell cmd connectivity airplane-mode disable
adb shell svc wifi enable
adb shell svc data enable
