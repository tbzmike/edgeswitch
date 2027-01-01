#!/usr/bin/env bash
# Dedicated Android emulator: exercise an in-place upgrade and the real settings/overlay.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
ADB=${ADB:-adb}
a(){ timeout 25 "$ADB" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
dump(){
 a shell uiautomator dump /sdcard/providers.xml >/dev/null &&
 a exec-out cat /sdcard/providers.xml
}
trap 'dump >diagnostics/providers.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/providers-crash.txt || true; a shell dumpsys window windows >diagnostics/providers-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1] not in ("Find a user app","Search EdgeSwitch settings"): continue
 if (n.get("text") or "").casefold() in (sys.argv[1].casefold(), ("✓ "+sys.argv[1]).casefold()) or n.get("content-desc")==sys.argv[1] or (n.get("text") or "").partition("\n")[0]==sys.argv[1]:
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:
   print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){
 for _ in {1..12};do
    if xy "$1";then return;fi
    # The emulator may show a platform ANR after device owner provisioning.
    # This is not EdgeSwitch's own UI. Wait for Android, then test the same
    # real setting; never bypass any app permission or freeze assertion.
    if dump | grep -Eq "Quickstep isn't responding|System UI isn't responding";then
       local pos
       if pos=$(xy Wait);then
          echo "Waiting for emulator System UI to recover" >&2
          a shell input tap $pos
          sleep 3
          if [[ "$1" == 'Search EdgeSwitch settings' ]];then
             a shell am start -W -n "$pkg/.MainActivity" >/dev/null
          fi
       fi
    fi
    sleep .6
 done
 echo "Missing: $1" >&2;return 1
}
tap(){ local p;p=$(waitxy "$1");a shell input tap $p; }
scroll(){
 local dims w h dims2
 dims=$(a shell wm size | tr -d '\r' | tail -1 | grep -oE '[0-9]+x[0-9]+')
 w=${dims%x*};h=${dims#*x}
 a shell input swipe "$((w/2))" "$((h*4/5))" "$((w/2))" "$((h/3))" 420
}
scrolltap(){
 local p
 for _ in {1..5};do
   if p=$(xy "$1"); then a shell input tap $p; return; fi
   scroll
 done
 echo "Missing after scrolling: $1" >&2;return 1
}
settings(){
 a shell am start -W -n "$pkg/.MainActivity" >/dev/null
 # The disposable emulator's launcher sometimes displays a system ANR
 # after boot; wait for it rather than confusing the dialog with our UI.
 if dump | grep -Eq "Quickstep isn't responding|System UI isn't responding";then
    tap Wait
    sleep 3
    a shell am start -W -n "$pkg/.MainActivity" >/dev/null
 fi
}
a install --no-incremental -r "$2"
a shell pm clear "$pkg"
a install --no-incremental -r "$1"
a install --no-incremental -r build/emulator-fixture.apk
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
# The latest app has skippable first-install setup. Leave all optional setup off
# so this test grants only the device-owner provider it exercises.
if xy 'Skip all tutorials' >/dev/null;then tap 'Skip all tutorials';fi
if xy 'Skip setup for now' >/dev/null;then tap 'Skip setup for now';fi
if xy 'Continue without sidebar' >/dev/null;then tap 'Continue without sidebar';fi
a install --no-incremental build/dhizuku-test.apk
a shell dpm set-device-owner --user 0 com.rosan.dhizuku/.server.DhizukuDAReceiver
a shell dumpsys device_policy > diagnostics/device-policy.txt
grep -F 'com.rosan.dhizuku/.server.DhizukuDAReceiver' diagnostics/device-policy.txt
settings
tap 'Search EdgeSwitch settings'
a shell input text dhizuku%sfreezer
tap 'Dhizuku freezer'
tap 'Connect Dhizuku'
tap Connect
done_grant=false
for _ in {1..22};do
 if dump | grep -q 'Dhizuku connected';then done_grant=true;break;fi
 for ok in 'Allow' 'Grant' 'Grant permission' 'Always allow' 'Allow all the time';do
    if pos=$(xy "$ok");then a shell input tap $pos;break;fi
 done
 sleep .5
done
[[ "$done_grant" == true ]]
if [[ ${TEST_FREEZE_ALL_COMBINED:-0} == 1 ]]; then
    source tests/freeze-all-combined.sh
    exit 0
fi
fixture=za.co.edgeswitch.testfixture
tap 'Find a user app'
a shell input text "$fixture"
a shell input keyevent KEYCODE_BACK
tap 'Edge Test App'
tap Freeze
waitxy 'Edge Test App · Frozen' >/dev/null
a shell dumpsys package "$fixture" > diagnostics/fixture-hidden.txt
grep -E 'User 0:.*hidden=true' diagnostics/fixture-hidden.txt
echo 'PASS: real Dhizuku set application hidden and EdgeSwitch kept the frozen app discoverable.'
a shell am force-stop "$pkg"
settings
tap 'Search EdgeSwitch settings'
a shell input text dhizuku%sfreezer
tap 'Dhizuku freezer'
waitxy 'Edge Test App · Frozen' >/dev/null
tap 'Edge Test App · Frozen'
tap 'Defrost and open'
for _ in {1..12};do
 a shell dumpsys activity activities > diagnostics/fixture-current-activity.txt
 if grep -E '(mResumedActivity|topResumedActivity)' diagnostics/fixture-current-activity.txt|grep -F "$fixture";then break;fi
 sleep .5
done
grep -E '(mResumedActivity|topResumedActivity)' diagnostics/fixture-current-activity.txt|grep -F "$fixture"
a shell dumpsys package "$fixture" > diagnostics/fixture-visible.txt
grep -E 'User 0:.*hidden=false' diagnostics/fixture-visible.txt
echo 'PASS: the frozen list survived EdgeSwitch restart, and Dhizuku defrosted and opened the fixture without root.'


# Use the existing Auto Freeze configuration and actual screen-off alarm.
a shell dumpsys battery unplug
a shell dumpsys deviceidle disable
a shell am force-stop "$fixture"
a shell am start -W -f 0x10008000 -n "$pkg/.MainActivity" >/dev/null
tap 'Start EdgeSwitch'
tap 'Search EdgeSwitch settings'
a shell input text auto%sfreeze
tap 'Auto Freeze'
scrolltap 'Freeze provider: Shizuku'
tap 'Dhizuku (user apps)'
scrolltap 'Choose user apps to freeze (0)'
tap 'Edge Test App'
tap Save
a shell appops set "$pkg" GET_USAGE_STATS allow
a shell am start -W -f 0x10008000 -n "$pkg/.MainActivity" >/dev/null
tap 'Search EdgeSwitch settings'
a shell input text auto%sfreeze
tap 'Auto Freeze'
scrolltap 'Screen-off delay: Off'
tap '1 minute'
tap Allow
echo "Auto Freeze configured for the one minute screen-off delay."
a shell input keyevent KEYCODE_HOME
a shell input keyevent KEYCODE_SLEEP
frozen=false
for _ in {1..42};do
 a shell dumpsys package "$fixture" > diagnostics/auto-freeze-hidden.txt
 if grep -Eq 'User 0:.*hidden=true' diagnostics/auto-freeze-hidden.txt;then frozen=true;break;fi
 sleep 3
done
[[ "$frozen" == true ]]
echo 'PASS: the screen-off Auto Freeze timer hid the configured app through Dhizuku.'
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell dumpsys package "$fixture" | grep -E 'User 0:.*hidden=true'
find_handle(){ a shell dumpsys window windows | python3 -c '
import re,sys
for entry in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
 if "EdgeSwitch handle}" not in entry.splitlines()[0]: continue
 match=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",entry)
 if match:
  left,top,right,bottom=map(int,match.groups())
  print((left+right)//2,(top+bottom)//2)
  break
else:sys.exit("EdgeSwitch handle missing")
'
}
handle=
for _ in {1..35};do
 if handle=$(find_handle 2>/dev/null) && [[ "$handle" =~ ^[0-9]+[[:space:]][0-9]+$ ]];then break;fi
 sleep 1
done
[[ "$handle" =~ ^[0-9]+[[:space:]][0-9]+$ ]]
sleep 1
a shell input tap $handle
tap 'Show keyboard'
a shell input text Edge%sTest%sApp
tap 'Edge Test App'
opened=false
for _ in {1..16};do
 a shell dumpsys activity activities > diagnostics/auto-freeze-opened.txt
 if grep -E '(mResumedActivity|topResumedActivity)' diagnostics/auto-freeze-opened.txt | grep -Fq "$fixture";then opened=true;break;fi
 sleep 1
done
[[ "$opened" == true ]]
a shell dumpsys package "$fixture" | grep -E 'User 0:.*hidden=false'
echo 'PASS: waking kept the app frozen, and opening it from EdgeSwitch defrosted and launched it.'

# Actual offline boot: connected Dhizuku device owner is a separate Android
# provider, not a claim that a rootless ADB/Shizuku process survives reboot.
boot_before=$(a shell settings get global boot_count | tr -d '\r')
boot_id_before=$(a shell cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r' || true)
echo "Pre-reboot boot count=$boot_before kernel boot ID=$boot_id_before"
a shell svc wifi disable
a shell svc data disable
a shell settings put global adb_wifi_enabled 0
if [[ ${TEST_COLD_REBOOT:-0} == 1 ]];then
    # A clean stop and cold start of the SAME Android virtual device, no
    # snapshots or data wipe. This is a real guest boot, not an app restart.
    avd=$(a emu avd name | tr -d '\r' | head -1)
    [[ "$avd" =~ ^[A-Za-z0-9_.-]+$ ]]
    port=${EV:-emulator-5554}; port=${port#emulator-}
    [[ "$port" =~ ^[0-9]+$ ]]
    a shell sync
    a emu kill
    for _ in {1..40};do
        if ! "$ADB" devices | grep -q "^emulator-$port[[:space:]]";then break;fi
        sleep .5
    done
    sleep 8
    echo "Cold booting existing AVD $avd, without snapshot or wipe"
    nohup "$ANDROID_HOME/emulator/emulator" -port "$port" -avd "$avd" -no-window -gpu swiftshader -noaudio -no-boot-anim -no-snapshot -camera-back virtualscene -camera-front none > diagnostics/cold-boot-emulator.txt 2>&1 < /dev/null &
else
    a reboot
fi
sleep 5
booted=false
after=; boot_id_after=; completed=; window=; activity=
# Require a new actual boot and the services needed for the same UI assertions.
# The guest may be slow to publish WindowManager after the device-owner reboot.
for i in {1..150};do
 completed=$(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
 if [[ "$completed" == 1 ]];then
   after=$(a shell settings get global boot_count 2>/dev/null | tr -d '\r' || true)
   boot_id_after=$(a shell cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r' || true)
   window=$(a shell service check window 2>/dev/null | tr -d '\r' || true)
   activity=$(a shell service check activity 2>/dev/null | tr -d '\r' || true)
   new_boot=false
   if [[ "$after" =~ ^[0-9]+$ && "$boot_before" =~ ^[0-9]+$ && "$after" -gt "$boot_before" ]];then new_boot=true;fi
   if [[ "$boot_id_before" =~ ^[a-f0-9-]{36}$ && "$boot_id_after" =~ ^[a-f0-9-]{36}$ && "$boot_id_before" != "$boot_id_after" ]];then new_boot=true;fi
   if [[ "$new_boot" == true && "$window" == *"window: found"* && "$activity" == *"activity: found"* ]];then
      booted=true;break
   fi
 fi
 if (( i % 10 == 0 ));then
   printf 'Boot readiness: completed=%s count=%s kernel=%s window=%s activity=%s\n' "$completed" "$after" "$boot_id_after" "$window" "$activity"
 fi
 sleep 2
done
printf 'Final boot readiness: completed=%s count=%s kernel=%s window=%s activity=%s\n' "$completed" "$after" "$boot_id_after" "$window" "$activity" | tee diagnostics/offline-boot-readiness.txt
[[ "$booted" == true ]]
a shell input keyevent KEYCODE_WAKEUP
dismissed=false
for _ in {1..30};do
 if a shell wm dismiss-keyguard 2>/dev/null;then dismissed=true;break;fi
 sleep 2
done
[[ "$dismissed" == true ]]
sleep 2
[[ $(a shell settings get global wifi_on | tr -d '\r') == 0 ]]
[[ $(a shell settings get global mobile_data | tr -d '\r') == 0 ]]
[[ $(a shell settings get global adb_wifi_enabled | tr -d '\r') == 0 ]]
a shell dumpsys device_policy | grep -F 'com.rosan.dhizuku/.server.DhizukuDAReceiver'
# No host restart of provider; only foreground user action after boot.
settings
tap 'Search EdgeSwitch settings'
a shell input text dhizuku%sfreezer
tap 'Dhizuku freezer'
tap 'Find a user app'
a shell input text "$fixture"
a shell input keyevent KEYCODE_BACK
tap 'Edge Test App'
tap Freeze
waitxy 'Edge Test App · Frozen' >/dev/null
a shell dumpsys package "$fixture" | grep -E 'User 0:.*hidden=true'
tap 'Edge Test App · Frozen'
tap 'Defrost and open'
offline_open=false
for _ in {1..20};do
 a shell dumpsys activity activities > diagnostics/offline-reboot-open.txt
 if grep -E '(mResumedActivity|topResumedActivity)' diagnostics/offline-reboot-open.txt | grep -Fq "$fixture";then offline_open=true;break;fi
 sleep .6
done
[[ "$offline_open" == true ]]
a shell dumpsys package "$fixture" | grep -E 'User 0:.*hidden=false'
echo 'PASS: device-owner Dhizuku freeze and defrost after actual offline reboot, Wi-Fi/mobile data/wireless debugging disabled.'
