#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 45 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
instrument=za.co.edgeswitch.descriptiontest/za.co.edgeswitch.sidebar.SemanticDescriptionInstrumentation
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
# Run immediately after semantic-search-device.sh; verified model and real
# independent app/settings/tag indexes are already in the target process data.
a shell am force-stop "$pkg"
if [[ $(a shell getprop ro.build.version.sdk | tr -d '\r') -ge 33 ]]; then
  a shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS
fi
restore(){ a shell svc wifi enable || true; a shell svc data enable || true; }
trap restore EXIT
trap 'a logcat -d > diagnostics/ai-refresh-log.txt || true' ERR
a shell svc wifi disable
a shell svc data disable
sleep 3
timeout 600 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -e mode ai-refresh "$instrument" | tee diagnostics/ai-refresh.txt
grep -F 'PASS: actual AI long press starts background catalog + semantic + HNSW refresh' diagnostics/ai-refresh.txt
