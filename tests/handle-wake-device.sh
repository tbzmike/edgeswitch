#!/usr/bin/env bash
set -Eeuo pipefail
adb_device(){ timeout 25 adb -s "${EV:-emulator-5554}" "$@"; }
app=za.co.edgeswitch.sidebar
mkdir -p diagnostics
trap 'adb_device shell dumpsys window windows >diagnostics/handle-windows.txt || true; adb_device shell logcat -d -s EdgeSwitch:V AndroidRuntime:E >diagnostics/handle-log.txt || true' ERR

adb_device install -r --no-incremental "$1"
adb_device shell appops set "$app" SYSTEM_ALERT_WINDOW allow
adb_device shell svc power stayon true
adb_device shell input keyevent KEYCODE_WAKEUP
adb_device shell wm dismiss-keyguard

tap_text(){
    local position
    position=$(adb_device shell uiautomator dump /sdcard/handle-test.xml >/dev/null
        adb_device exec-out cat /sdcard/handle-test.xml | python3 -c '
import re, sys, xml.etree.ElementTree as xml
for node in xml.parse(sys.stdin).iter("node"):
    if sys.argv[1] in (node.get("text"), node.get("content-desc")):
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
        if left < right and top < bottom:
            print((left + right) // 2, (top + bottom) // 2)
            break
else:
    sys.exit("Missing UI control: " + sys.argv[1])
' "$1") || return 1
    read -r x y <<<"$position"
    adb_device shell input tap "$x" "$y"
}

window_state(){
    adb_device shell dumpsys window windows | python3 -c '
import re, sys
windows = re.split(r"\n\s*Window #\d+", sys.stdin.read())[1:]
handles = [w for w in windows if "EdgeSwitch handle}" in w.splitlines()[0]]
if sys.argv[1] == "absent":
    sys.exit(bool(handles))
if len(handles) != 1:
    sys.exit(1)
handle = handles[0]
if "Surface: shown=true" not in handle or "mDrawState=HAS_DRAWN" not in handle:
    sys.exit(1)
frame = re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", handle)
if not frame:
    sys.exit(1)
left, top, right, bottom = map(int, frame.groups())
assert left < right and top < bottom
print((left + right) // 2, (top + bottom) // 2)
' "$1"
}

wait_window(){
    for _ in {1..30}; do
        if window_state "$1"; then return; fi
        sleep .35
    done
    echo "Handle failed to reach $1 state" >&2
    return 1
}

adb_device shell am start -W -n "$app/.MainActivity" >/dev/null
if ! tap_text 'Start EdgeSwitch'; then
    tap_text 'Continue to EdgeSwitch'
    tap_text 'Start EdgeSwitch'
fi
adb_device shell input keyevent KEYCODE_HOME
wait_window drawn >/dev/null
for cycle in {1..5}; do
    adb_device shell input keyevent KEYCODE_SLEEP
    wait_window absent
    adb_device shell input keyevent KEYCODE_WAKEUP
    adb_device shell wm dismiss-keyguard
    read -r x y <<<"$(wait_window drawn)"
    sleep .75
    adb_device shell input tap "$x" "$y"
    tap_text 'Close'
    echo "PASS: cycle $cycle restored a single drawn handle and it opened the sidebar."
done

adb_device shell am start -W -n "$app/.MainActivity" >/dev/null
tap_text 'Search EdgeSwitch settings'
adb_device shell input text stop%sedgeswitch
adb_device shell input keyevent KEYCODE_BACK
tap_text 'Stop EdgeSwitch'
adb_device shell input keyevent KEYCODE_SLEEP
adb_device shell input keyevent KEYCODE_WAKEUP
adb_device shell wm dismiss-keyguard
sleep 1
wait_window absent
echo 'PASS: the handle stays off after explicitly stopping the sidebar.'
