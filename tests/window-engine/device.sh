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
a shell logcat -c
results=$(mktemp)
trap 'rm -f "$results"' EXIT
if [[ "${FIXTURE_CHILD_PROBE:-0}" == 1 ]]; then
    mkdir -p diagnostics
    set +e
    explicit="${FIXTURE_EXPLICIT_DISPLAY:-false}"
    variant="$explicit-${NATIVE_CHILD:-false}-${CHILD_ACTIVITY_CONTEXT:-false}"
    a shell am instrument -w -r -e nativeChild "${NATIVE_CHILD:-false}" -e childActivityContext "${CHILD_ACTIVITY_CONTEXT:-false}" -e fixtureChildProbe true -e fixtureExplicitDisplay "$explicit" "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    a shell dumpsys activity activities > "diagnostics/fixture-$variant-activities.txt"
    a shell dumpsys window displays > "diagnostics/fixture-$variant-displays.txt"
    a shell logcat -d -s ActivityTaskManager WindowManager SmartMini EdgeSwitchFixture > "diagnostics/fixture-$variant-launch.txt"
    a exec-out screencap -p > "diagnostics/fixture-$variant-phone.png"
    set -e
    if [[ "$explicit" == true ]]; then
        grep -F 'Explicit display child remained floating.' "$results"
    else
        grep -F 'Separate fixture child remained floating.' "$results"
    fi
elif [[ "${CHROME_CHILD_PROBE:-0}" == 1 ]]; then
    mkdir -p diagnostics
    set +e
    a shell am instrument -w -r -e chromeChildProbe true "$qa/fr.neamar.kiss.freeform.WindowEngineInstrumentation" | tee "$results"
    a shell dumpsys activity activities > diagnostics/activities.txt
    a shell dumpsys window displays > diagnostics/displays.txt
    a shell dumpsys package com.android.chrome > diagnostics/chrome-package.txt
    a shell logcat -d -s ActivityTaskManager WindowManager SmartMini > diagnostics/launch.txt
    a exec-out screencap -p > diagnostics/phone.png
    set -e
    grep -F 'Chrome Settings remained floating.' "$results"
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
