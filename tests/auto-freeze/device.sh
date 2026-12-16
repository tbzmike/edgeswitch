#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 25 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /sdcard/es-freeze-ui.xml; a shell uiautomator dump /sdcard/es-freeze-ui.xml >/dev/null 2>&1; a exec-out cat /sdcard/es-freeze-ui.xml; }
trap 'dump > diagnostics/auto-freeze.xml || true; a shell logcat -d -s AndroidRuntime:E > diagnostics/auto-freeze-crash.txt || true' ERR
xy(){
  dump | python3 -c '
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse(sys.stdin).iter("node"):
    if n.get("class")=="android.widget.EditText" and sys.argv[1] not in ("Search EdgeSwitch settings","Search app or package"):
        continue
    txt=n.get("text","") or n.get("content-desc","")
    if txt.casefold()==sys.argv[1].casefold() or txt.casefold().startswith(sys.argv[1].casefold()+"\n"):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit(1)
' "$1" 2>/dev/null
}
position(){ for _ in {1..8}; do if xy "$1"; then return; fi; sleep .5; done; echo "Did not find: $1" >&2; return 1; }
tap(){ local pos; pos=$(position "$1"); a shell input tap $pos; }
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a install -r --no-incremental "$3"
a shell pm clear "$pkg"
a shell pm enable --user 0 "$fixture"
a shell appops set "$pkg" GET_USAGE_STATS allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
settings(){
    a shell am start -W -n "$pkg/.MainActivity"
    if xy 'Continue to EdgeSwitch' >/dev/null; then tap 'Continue to EdgeSwitch'; fi
    tap 'Search EdgeSwitch settings'
    a shell input text Auto%sFreeze
    tap 'Auto Freeze'
}
settings
tap 'Screen-off delay: Off'
position '30 minutes' >/dev/null
tap 'Cancel'
tap 'Choose user apps to freeze (0)'
tap 'Edge Test App'
tap 'Save'
position 'Choose user apps to freeze (1)' >/dev/null
tap 'Screen-off delay: Off'
tap '30 minutes'
position 'Enable Auto Freeze?' >/dev/null
tap 'Cancel'
position 'Screen-off delay: Off' >/dev/null
a shell am force-stop "$pkg"
settings
position 'Choose user apps to freeze (1)' >/dev/null
position 'Screen-off delay: Off' >/dev/null
a shell pm list packages -e | tr -d '\r' | grep -Fx "package:$fixture"
echo 'PASS: selected app persisted, 30 minutes offered but not preset, declining root confirmation leaves Auto Freeze off and the selected app enabled.'
tap 'Manage user and system apps'
tap 'Search app or package'
a shell input text za.co.edgeswitch.testfixture
position 'za.co.edgeswitch.testfixture' >/dev/null
a shell input keyevent 4
tap 'Edge Test App'
position 'Run app' >/dev/null
position 'Add to Launcher' >/dev/null
position 'Configure in other apps' >/dev/null
tap 'Freeze'
position 'Freeze Edge Test App?' >/dev/null
tap 'Cancel'
a shell pm list packages -e | tr -d '\r' | grep -Fx "package:$fixture"
tap 'Clear'
tap 'Search app or package'
a shell input text za.co.edgeswitch
a shell input keyevent 4
coords_a=$(position 'Auto Freeze Edge Test App')
coords_b=$(position 'Auto Freeze Edge Test Companion')
a shell input swipe $coords_a $coords_b 650
checked(){
    dump | python3 -c '
import sys,xml.etree.ElementTree as ET
state={n.get("content-desc"):n.get("checked") for n in ET.parse(sys.stdin).iter("node")}
assert state.get("Auto Freeze Edge Test App")==sys.argv[1] and state.get("Auto Freeze Edge Test Companion")==sys.argv[2], state
' "$1" "${2:-$1}"
}
checked false
a shell input swipe $coords_a $coords_b 650
checked true
tap 'Auto Freeze Edge Test App'
checked false true
tap 'Auto Freeze Edge Test App'
checked true true
read -r bx by <<< "$coords_b"
a shell input swipe "$bx" "$by" "$((bx+3))" "$((by+5))" 100
checked true false
tap 'Auto Freeze Edge Test Companion'
checked true true
echo 'PASS: individual checks and small tap movement do not select neighboring apps.'
tap 'Bulk actions'
tap 'Freeze all checked apps'
position 'Freeze 2' >/dev/null
tap 'Edge Test Companion'
position 'Freeze 1' >/dev/null
tap 'Cancel'
checked true true
tap 'Bulk actions'
tap 'Unfreeze all checked apps'
position 'Unfreeze 2' >/dev/null
tap 'Edge Test App'
position 'Unfreeze 1' >/dev/null
tap 'Cancel'
checked true true
a shell pm list packages -e | tr -d '\r' | grep -Fx "package:$fixture"
echo 'PASS: freeze and unfreeze bulk pickers can exclude apps without changing Auto Freeze selection or app state.'
tap 'Clear'
a shell pm disable-user --user 0 "$fixture"
a shell am force-stop "$pkg"
settings
tap 'Manage user and system apps'
tap 'Search app or package'
a shell input text za.co.edgeswitch
a shell input keyevent 4
tap 'Filter'
tap 'Only not frozen apps'
tap 'Done'
position 'Edge Test Companion' >/dev/null
if xy 'Edge Test App'; then echo 'Not frozen filter included the disabled app' >&2; exit 1; fi
tap 'Filter'
tap 'Only frozen apps'
tap 'Done'
position 'Edge Test App' >/dev/null
if xy 'Edge Test Companion'; then echo 'Frozen filter included an enabled app' >&2; exit 1; fi
tap 'Filter'
tap 'Reset'
a shell pm enable --user 0 "$fixture"
echo 'PASS: frozen and not-frozen are exclusive and match package state rather than checkboxes.'
tap 'Clear'
tap 'System apps'
position 'Set up a screen lock' >/dev/null
tap 'Cancel'
a shell locksettings set-pin 4826
try_unlock(){
    tap 'System apps'
    sleep 3
    # AOSP may enter the credential screen directly or offer "Use PIN".
    if xy 'Use PIN' >/dev/null; then tap 'Use PIN'; fi
}
try_unlock
a shell input keyevent KEYCODE_BACK
sleep 1
position 'User apps' >/dev/null
if xy 'Protected: Settings'; then echo 'Canceled auth showed system controls' >&2; exit 1; fi
try_unlock
a shell input text 4826
a shell input keyevent KEYCODE_ENTER
sleep 2
tap 'Search app or package'
a shell input text com.android.settings
position 'com.android.settings' >/dev/null
a shell input keyevent KEYCODE_BACK
dump | python3 -c '
import sys,xml.etree.ElementTree as ET
nodes=list(ET.parse(sys.stdin).iter("node"))
assert any(n.get("content-desc")=="Protected: Settings" and n.get("enabled")=="false" and n.get("checked")=="false" for n in nodes)
assert any(n.get("text")=="Bulk actions" and n.get("enabled")=="true" for n in nodes)
'
tap 'Settings'
if xy 'Freeze' >/dev/null; then echo 'Protected Settings offered Freeze' >&2; exit 1; fi
tap 'Cancel'
tap 'User apps'
try_unlock
a shell input keyevent KEYCODE_BACK
position 'User apps' >/dev/null
if xy 'Protected: Settings'; then echo 'Switching tabs should have relocked System apps' >&2; exit 1; fi
a shell input keyevent KEYCODE_BACK
tap 'Lock Freezer on entry: Off'
sleep 2
a shell input text 4826
a shell input keyevent KEYCODE_ENTER
position 'Lock Freezer on entry: On' >/dev/null
a shell am force-stop "$pkg"
settings
position 'Freezer locked' >/dev/null
if xy 'Manage user and system apps'; then echo 'Entry lock leaked the freezer manager link' >&2; exit 1; fi
tap 'Unlock Freezer'
sleep 2
a shell input keyevent KEYCODE_BACK
position 'Freezer locked' >/dev/null
tap 'Unlock Freezer'
sleep 2
a shell input text 4826
a shell input keyevent KEYCODE_ENTER
tap 'Manage user and system apps'
position 'User apps' >/dev/null
echo 'PASS: optional entry lock survives restart; cancel stays locked and the enrolled PIN unlocks the Freezer.'
a shell pm list packages -e | tr -d '\r' | grep -Fx 'package:com.android.settings'
echo 'PASS: System apps needs device authentication, and protected Android Settings cannot be selected or frozen.'
a shell am force-stop "$pkg"
settings
tap 'Unlock Freezer'
sleep 2
a shell input text 4826
a shell input keyevent KEYCODE_ENTER
position 'Lock Freezer on entry: On' >/dev/null
a shell input swipe 480 1430 480 400 400
position 'Apps with notifications' >/dev/null
position 'Apps on foreground' >/dev/null
exception_states(){
    dump | python3 -c '
import sys,xml.etree.ElementTree as ET
nodes=list(ET.parse(sys.stdin).iter("node"))
v={n.get("text"): n.get("checked") for n in nodes if n.get("class")=="android.widget.Switch"}
assert [v.get(k) for k in ("Charging","Apps with notifications","Apps on foreground")]==sys.argv[1:], v
' "$@"
}
exception_states true false true
tap 'Charging'
tap 'Apps with notifications'
tap 'Apps on foreground'
exception_states false true false
a shell am force-stop "$pkg"
settings
tap 'Unlock Freezer'
sleep 2
a shell input text 4826
a shell input keyevent KEYCODE_ENTER
position 'Lock Freezer on entry: On' >/dev/null
a shell input swipe 480 1430 480 400 400
exception_states false true false
a shell locksettings clear --old 4826
mkdir -p diagnostics/key-test
a shell pm grant za.co.edgeswitch.dragfixture android.permission.POST_NOTIFICATIONS
a shell am start -W -n za.co.edgeswitch.dragfixture/.StubActivity --ez test_notification true
for _ in {1..10}; do
    a shell cmd notification list | tr -d '\r' > diagnostics/notification-keys.txt
    if grep -Fq '|za.co.edgeswitch.dragfixture|801|' diagnostics/notification-keys.txt; then break; fi
    sleep 1
done
javac -d diagnostics/key-test src/main/java/za/co/edgeswitch/sidebar/FreezeNotificationKeys.java tests/auto-freeze/NotificationKeysTest.java
java -cp diagnostics/key-test za.co.edgeswitch.sidebar.NotificationKeysTest diagnostics/notification-keys.txt
rm -f diagnostics/notification-keys.txt
echo 'PASS: the three Auto Freeze exceptions are independently configurable and persist across restart.'
