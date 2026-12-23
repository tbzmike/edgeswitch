#!/usr/bin/env bash
# Android 16 disposable emulator. Uses synthetic apps; does not read window contents via Accessibility.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
pkg=za.co.edgeswitch.sidebar; component="$pkg/.ForegroundEnableService"
fixture=za.co.edgeswitch.testfixture
a(){ timeout 35 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a install -r --no-incremental "${1:-build/emulator-app.apk}"
a install -r --no-incremental "${2:-build/emulator-fixture.apk}"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell svc power stayon true
a shell wm size 1080x2400
old_services=$(a shell settings get secure enabled_accessibility_services | tr -d '\r')
old_enabled=$(a shell settings get secure accessibility_enabled | tr -d '\r')
restore_key(){
    if [[ $2 == null ]];then
        a shell settings delete secure "$1" >/dev/null || true
    else
        a shell settings put secure "$1" "$2" >/dev/null || true
    fi
}
restore(){
    restore_key enabled_accessibility_services "$old_services"
    restore_key accessibility_enabled "$old_enabled"
}
trap restore EXIT
dump(){ a shell uiautomator dump /sdcard/es-hide.xml >/dev/null 2>&1 && a exec-out cat /sdcard/es-hide.xml; }
xy(){
    dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for v in E.parse(sys.stdin).iter("node"):
 if any(needle in v.get(f,"").casefold() for f in ("text","content-desc")):
  x,y,r,b=map(int,re.findall(r"\d+",v.get("bounds")))
  if r>x and b>y:
   print((x+r)//2,(y+b)//2);sys.exit(0)
sys.exit(1)' "$1" 2>/dev/null
}
tap(){ local p; for _ in {1..8};do if p=$(xy "$1");then a shell input tap $p;return;fi;sleep .4;done;echo "Missing UI: $1" >&2;return 1; }
exists(){ a shell dumpsys window windows | grep -F 'EdgeSwitch handle}' >/dev/null; }
wait_handle(){
    local state=$1
    for _ in {1..15};do
        if exists;then [[ $state == shown ]]&&return 0;else [[ $state == hidden ]]&&return 0;fi
        sleep .4
    done
    echo "Handle did not become $state" >&2
    return 1
}
diag(){ mkdir -p diagnostics; dump > diagnostics/hidden-handle-ui.xml || true; a shell dumpsys window windows > diagnostics/hidden-handle-windows.txt || true; a shell dumpsys accessibility > diagnostics/hidden-handle-accessibility.txt || true; }
trap diag ERR
a shell am force-stop "$pkg"
a shell am start -W -n "$pkg/.MainActivity" >/dev/null
if xy 'Welcome to EdgeSwitch' >/dev/null;then
    tap 'Skip setup for now'
    if xy 'Continue without sidebar' >/dev/null;then tap 'Continue without sidebar';fi
fi
tap 'Start EdgeSwitch'
wait_handle shown
new_services=$component
[[ $old_services == null || -z $old_services ]] || new_services="$old_services:$component"
a shell settings put secure enabled_accessibility_services "$new_services"
a shell settings put secure accessibility_enabled 1
a shell am start -W -n "$fixture/.FixtureActivity" >/dev/null
wait_handle shown
echo 'PASS: granting the existing service alone does not hide the handle.'
a shell am start -W -n "$pkg/.MainActivity" >/dev/null
tap 'Search EdgeSwitch settings'
a shell input text hide%shandle
tap 'Hide handle in selected apps'
tap 'Hide handle in selected apps'
tap 'Choose apps'
# Settings supports many installed apps; the test fixture is among the E apps.
for _ in {1..12};do
    if pos=$(xy 'Edge Test App');then a shell input tap $pos;break;fi
    a shell input swipe 530 1500 530 650 330
done
[[ -n ${pos:-} ]]
tap 'Save'
a shell input keyevent KEYCODE_HOME
wait_handle shown
a shell am start -W -n "$fixture/.FixtureActivity" >/dev/null
wait_handle hidden
# A transient shade/overlay is not another application.
a shell cmd statusbar expand-notifications
sleep 1
wait_handle hidden
a shell cmd statusbar collapse
# A screen-off/on cycle under the blocked Activity retains its exclusion.
a shell input keyevent KEYCODE_SLEEP
wait_handle hidden
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
sleep .8
wait_handle hidden
a shell input keyevent KEYCODE_HOME
wait_handle shown
echo 'PASS: excluded fixture hides the handle, window chrome and wake do not restore it, Home shows it again.'
a shell am start -W -n "$fixture/.FixtureActivity" >/dev/null
wait_handle hidden
restore
wait_handle shown
echo 'PASS: revoking Accessibility while a blocked app is open restores the handle.'
