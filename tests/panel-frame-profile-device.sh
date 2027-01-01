#!/usr/bin/env bash
# Native, actual user-input frame pacing exercise: disposable emulators ONLY.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
diagnostics="${EDGE_PROFILE_DIAGNOSTICS:-diagnostics}"
mkdir -p "$diagnostics"
if [[ "${EDGE_PROFILE_ORDER:-AB}" == ABBA ]];then
    # All four fresh app installs on one emulator give the matched order.
    # Keep the two pairs separately parseable because trace clocks differ.
    for order in AB BA;do
        EDGE_PROFILE_ORDER="$order" EDGE_PROFILE_REPEAT="${EDGE_PROFILE_REPEAT:-2}" \
            EDGE_PROFILE_DIAGNOSTICS="$diagnostics/$order" bash tests/panel-frame-profile-device.sh
    done
    python3 tests/edge-frame-profile-balanced-report.py "$diagnostics" | tee "$diagnostics/profile-balanced-comparison.txt"
    exit
fi
a(){ timeout 840 adb -s emulator-5554 "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
runner=$(python3 - <<'PY'
import xml.etree.ElementTree as E
r=E.parse('tests/shizuku-runtime/AndroidManifest.xml').getroot()
print(r.get('package')+'/'+r.find('instrumentation').get('{http://schemas.android.com/apk/res/android}name'))
PY
)
trap 'a shell logcat -d > "$diagnostics/profile-last-log.txt" || true; a shell dumpsys window windows > "$diagnostics/profile-last-windows.txt" || true' ERR
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
for key in window_animation_scale transition_animation_scale animator_duration_scale; do
    a shell settings put global "$key" 1
done
# Same real launcher aliases for both APKs. A fresh EdgeSwitch install before
# each version restores identical preferences/history. This is deliberate:
# upgrade tests are separate, and deleting a person's app data is forbidden.
for f in build/profile-fixtures/profile*.apk build/emulator-fixture.apk; do
    a install --no-incremental -r "$f"
done
cat > "$diagnostics/edge-profile.pbtx" <<'CFG'
buffers { size_kb: 32768 fill_policy: RING_BUFFER }
data_sources { config { name: "android.surfaceflinger.frametimeline" target_buffer: 0 } }
write_into_file: true
file_write_period_ms: 2000
max_file_size_bytes: 100663296
duration_ms: 900000
CFG
# API 34/36 built-in native Perfetto frame timeline. If the source isn't
# supported, don't fake presentation metrics: app draw/looper timing still
# produces a useful explicitly labelled diagnostic.
trace_pid=''
end_trace(){
    if [[ "$trace_pid" =~ ^[0-9]+$ ]];then
        a shell kill -INT "$trace_pid" >/dev/null 2>&1 || true
        for _ in {1..30}; do
            if ! a shell "test -d /proc/$trace_pid";then break;fi
            sleep .3
        done
    fi
}
# Counterbalance order across independent jobs on each API. The default
# remains baseline-first for legacy callers. Caller should run both AB and BA
# and compare paired per-scenario medians, not pool distinct trace clocks.
case "${EDGE_PROFILE_ORDER:-AB}" in
    AB) versions=(baseline candidate);;
    BA) versions=(candidate baseline);;
    *) echo "invalid EDGE_PROFILE_ORDER" >&2; exit 2;;
esac
printf 'PROFILE_ORDER %s\n' "${EDGE_PROFILE_ORDER:-AB}"
for version in "${versions[@]}";do
    { date -u; uptime; a shell dumpsys thermalservice; a shell dumpsys battery; } >"$diagnostics/profile-$version-environment-before.txt" 2>&1 || true
    if [[ "$version" == baseline ]];then apk=build/emulator-perf-baseline.apk;else apk=build/emulator-app.apk;fi
    [[ -f "$apk" ]]
    a uninstall "$pkg" >/dev/null 2>&1 || true
    # Embedded shell-mode daemon can outlive the app on some emulator images.
    # Terminate ONLY its exact test process, never a device-owner process.
    daemon=$(a shell pidof edgeswitch_engine_server 2>/dev/null | tr -d '\r' || true)
    for pid in $daemon;do [[ "$pid" =~ ^[0-9]+$ ]] && a shell kill "$pid" || true;done
    python3 embedded-engine/smoke.py "$apk" unused unused --own-only --release
    a install --no-incremental -r build/emulator-saved-enable.apk
    a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
    a shell appops set "$pkg" GET_USAGE_STATS allow
    a shell input keyevent KEYCODE_HOME
    sleep 1
    remote="/data/misc/perfetto-traces/edge-profile-$version.pftrace"
    a shell rm -f "$remote" || true
    trace_pid=$(a shell perfetto --background-wait --txt -c - -o "$remote" < "$diagnostics/edge-profile.pbtx" 2>"$diagnostics/profile-trace-$version-start.log" | tr -d '\r' | tail -1 || true)
    if [[ "$trace_pid" =~ ^[0-9]+$ ]];then
        echo "PROFILE_NATIVE_SOURCE $version Perfetto FrameTimeline running"
    else
        echo "PROFILE_NATIVE_SOURCE $version unavailable; inspect trace start log; app-only pacing/draw data retained"
    fi
    set +e
    a shell am instrument -w -e profileFramesTest true -e profileRepeats "${EDGE_PROFILE_REPEAT:-1}" -e profileShortcutRows "${EDGE_PROFILE_SHORTCUT_ROWS:-false}" "$runner" | tee "$diagnostics/profile-$version.txt"
    inst=${PIPESTATUS[0]}
    set -e
    end_trace
    a pull "$remote" "$diagnostics/profile-$version.pftrace" || true
    a shell rm -f "$remote" || true
    trace_pid=''
    a shell dumpsys gfxinfo "$pkg" framestats >"$diagnostics/profile-$version-gfxinfo.txt" || true
    for mode in 0 1 2;do for pair in '0-2' '0-4' '4-0';do
        name="edge-profile-$mode-$pair.png"
        a pull "/sdcard/$name" "$diagnostics/$version-$name" || true
        a shell rm -f "/sdcard/$name" || true
    done;done
    [[ "$inst" == 0 ]]
    grep -F 'PASS: real animated floating panel, scroll, tab and launch frame profile across Full Compact Simple.' "$diagnostics/profile-$version.txt"
    { date -u; uptime; a shell dumpsys thermalservice; a shell dumpsys battery; } >"$diagnostics/profile-$version-environment-after.txt" 2>&1 || true
done

# Use the official Perfetto trace_processor on the host. query-only tool;
# no UI snapshots or private data are fetched. A runner may preinstall it.
processor="${EDGE_TRACE_PROCESSOR:-}"
if [[ -z "$processor" ]];then processor=$(command -v trace_processor_shell || true);fi
if [[ -z "$processor" ]];then
    processor=build/edge-trace-processor
    if [[ ! -x "$processor" ]];then
        if curl -fsSL --retry 2 --max-time 90 https://get.perfetto.dev/trace_processor -o "$processor";then
            chmod +x "$processor"
        else
            processor=''
        fi
    fi
fi
python3 tests/edge-frame-profile-report.py "$diagnostics" "$processor" | tee "$diagnostics/profile-comparison.txt"
