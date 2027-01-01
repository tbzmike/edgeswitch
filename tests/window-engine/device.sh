#!/usr/bin/env bash
# Uses root on a disposable emulator with a Google APIs userdebug image.
set -euo pipefail
cd "$(dirname "$0")/../.."
ADB=${ADB:-adb}
EV=${EV:-emulator-5554}
a() { "$ADB" -s "$EV" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
qa=za.co.edgeswitch.windowtest
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
api=$(a shell getprop ro.build.version.sdk | tr -d '\r')
[[ $api == 35 || $api == 36 ]]
[[ $(a shell su 0 id -u | tr -d '\r') == 0 ]]
a shell pm disable-user --user 0 com.google.android.gms/.setupservices.CoverSheetWelcomeActivity >/dev/null 2>&1 || true
a shell settings put global enable_freeform_support 1
a shell settings put global force_resizable_activities 1
a shell settings put secure show_ime_with_hard_keyboard 1
for apk in emulator-app emulator-fixture emulator-window-test; do
    a install -r --no-incremental "build/$apk.apk"
done
a shell pm clear "$pkg"
a shell pm clear "$fixture"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
# Complete the real first-run guide before opening/moving fixture tasks, so it
# cannot reappear as the home content when the first miniature is created.
a shell am start -W -n "$pkg/.MainActivity"
source "$(dirname "$0")/../finish-whats-new-guide.sh"
finish_whats_new_guide a
if [[ "${MANAGED_CHOOSER_ONLY:-0}" == 1 || "${LINK_COPY_ONLY:-0}" == 1 ]]; then
    a install -r --no-incremental build/emulator-file-handler.apk
fi
if [[ "${MANAGED_CHOOSER_ONLY:-0}" == 1 ]]; then
    a install -r --no-incremental build/shizuku-test.apk
    a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so'
fi
a shell logcat -c
results=$(mktemp)
trap 'rm -f "$results"' EXIT
mkdir -p diagnostics
trap 'a shell dumpsys activity activities > diagnostics/managed-tasks.txt || true; a shell dumpsys window windows > diagnostics/managed-windows.txt || true; a shell logcat -d -s Edge103Test:V AndroidRuntime:E > diagnostics/managed-test-log.txt || true; a exec-out screencap -p > diagnostics/managed-screen.png || true' ERR
if [[ "${LINK_COPY_ONLY:-0}" == 1 ]]; then
    a shell am instrument -w -r -e linkCopyOnly true "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    grep -F 'Exact original URL copied in VIEW, share and private QR choosers.' "$results"
elif [[ "${MANAGED_CHOOSER_ONLY:-0}" == 1 ]]; then
    a shell am instrument -w -r -e managedChooserOnly true "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    grep -F 'Exact managed chooser controls and ordinary panel preference passed.' "$results"
elif [[ "${HANDLE_ONLY:-0}" == 1 ]]; then
    a shell am instrument -w -r -e handleOnly true "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    grep -F 'EdgeSwitch free handle and keyboard clearance passed.' "$results"
elif [[ "${ROW_ACTIONS_ONLY:-0}" == 1 ]]; then
    a shell am instrument -w -r -e rowActionsOnly true "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    grep -F 'EdgeSwitch row quick actions passed.' "$results"
elif [[ "${SCREEN_ONLY:-0}" == 1 ]]; then
    a shell am instrument -w -r -e screenOnly true "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    grep -F 'Screen-off miniature, floating and playback checks passed.' "$results"
elif [[ "${MINIATURE_ONLY:-0}" == 1 ]]; then
    a shell am instrument -w -r -e miniatureOnly true "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    grep -F 'EdgeSwitch hidden miniature checks passed.' "$results"
else
    a shell am instrument -w -r "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    grep -F 'EdgeSwitch live window checks passed.' "$results"
fi
grep -qx 'INSTRUMENTATION_CODE: -1' "$results"
