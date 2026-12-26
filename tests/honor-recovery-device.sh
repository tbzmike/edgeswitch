#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 25 adb -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edgeswitch-honor.xml >/dev/null && a exec-out cat /sdcard/edgeswitch-honor.xml; }
diagnose(){
 echo "HONOR recovery test failed at line $1" >&2
 dump >diagnostics/honor-recovery.xml || true
 a shell dumpsys activity services "$pkg" >diagnostics/honor-recovery-services.txt || true
 a shell dumpsys activity exit-info "$pkg" >diagnostics/honor-recovery-exits.txt || true
 a shell logcat -d >diagnostics/honor-recovery-log.txt || true
}
trap 'diagnose "$LINENO"' ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
 if n.get("class")=="android.widget.EditText" and needle!="search edgeswitch settings":continue
 if n.get("text","").casefold()==needle or n.get("content-desc","").casefold()==needle:
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:print((l+r)//2,(t+b)//2);sys.exit(0)
sys.exit(1)
' "$1" 2>/dev/null; }
findxy(){ for _ in {1..6}; do xy "$1" && return; sleep .5; done; echo "Missing control: $1" >&2; return 1; }
tap(){ local p; p=$(findxy "$1"); a shell input tap $p; }
settings(){ a shell am start -W -n "$pkg/.MainActivity" >/dev/null; }
clear_search_if_needed(){ if xy 'Clear settings search' >/dev/null; then tap 'Clear settings search'; fi; }
pid(){ a shell pidof "$pkg" | tr -d '\r' || true; }
service(){ a shell dumpsys activity services "$pkg" | grep 'ServiceRecord.*SidebarService' >/dev/null; }
handle(){ a shell dumpsys window windows | python3 -c '
import re,sys
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read())[1:]:
 if "EdgeSwitch handle}" in w.splitlines()[0] and ("Surface: shown=true" in w or "mDrawState=HAS_DRAWN" in w):sys.exit(0)
sys.exit(1)
'; }
wait_handle(){ for _ in {1..30}; do handle && return; sleep .5; done; return 1; }
# Exercise the simulated HONOR and the unmodified non-HONOR release separately.
a uninstall "$pkg" >/dev/null || true
if [[ ${TEST_GENERIC_WATCHDOG:-0} == 1 ]]; then
 a install --no-incremental build/emulator-app.apk
else
 a install --no-incremental build/emulator-honor-recovery.apk
fi
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
settings
findxy 'Skip setup for now' >/dev/null
tap 'Skip setup for now'
findxy 'Start EdgeSwitch' >/dev/null
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
# Default-off on the general release, without any watchdog service or recovery.
if [[ ${TEST_GENERIC_WATCHDOG:-0} == 1 ]]; then
 clear_search_if_needed
tap 'Search EdgeSwitch settings'
 a shell input text shizuku%swatchdog
 a shell input keyevent KEYCODE_BACK
 tap 'Shizuku watchdog'
 findxy 'Turn on' >/dev/null
 tap Close
 a shell input keyevent KEYCODE_HOME
 wait_handle
 if a shell pidof "$pkg:honor_watchdog" >/dev/null; then echo 'Watchdog unexpectedly running by default' >&2; exit 1; fi
 old=$(pid);[[ "$old" =~ ^[0-9]+$ ]]
 a shell input keyevent KEYCODE_SLEEP
 a shell su 0 kill -9 "$old"
 sleep 18
 if service; then echo 'Generic sidebar unexpectedly recovered without opt-in' >&2; exit 1; fi
 a shell input keyevent KEYCODE_WAKEUP
 a shell wm dismiss-keyguard
 settings
 findxy 'Sidebar is off' >/dev/null
 echo 'PASS: generic model direct search control and default-off behavior; no recovery until opted in.'
else
# Settings status is accessible and reflects the actual manufacturer-specific policy.
clear_search_if_needed
tap 'Search EdgeSwitch settings'
a shell input text honor%sbackground
a shell input keyevent KEYCODE_BACK
tap 'HONOR background protection'
findxy 'HONOR background protection' >/dev/null
tap Close
a shell input keyevent KEYCODE_HOME
wait_handle
old=$(pid);[[ "$old" =~ ^[0-9]+$ ]]
# Root on disposable Google APIs emulator is used solely to simulate a non-force-stop process death.
a root
a wait-for-device
[[ "$(a shell id -u | tr -d '\r')" == 0 ]]
a shell input keyevent KEYCODE_SLEEP
sleep 1
a shell kill -9 "$old"
new=
for _ in {1..70}; do
 new=$(pid)
 if [[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]] && service; then break; fi
 sleep 1
done
[[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]]
service
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
wait_handle
settings
findxy 'Sidebar is on' >/dev/null
# Deliberate stop must cancel sticky recovery and leave the handle gone.
clear_search_if_needed
tap 'Search EdgeSwitch settings'
a shell input text stop%sedgeswitch
a shell input keyevent KEYCODE_BACK
tap 'Stop EdgeSwitch'
findxy 'Sidebar is off' >/dev/null
sleep 10
if service; then echo 'Sidebar restarted after deliberate Stop' >&2;exit 1;fi
if handle; then echo 'Handle reappeared after deliberate Stop' >&2;exit 1;fi
tap 'Clear settings search'
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
a shell input keyevent KEYCODE_HOME
a shell am force-stop "$pkg"
sleep 10
if service; then echo 'Sidebar restarted after Android force-stop' >&2;exit 1;fi
settings
findxy 'Sidebar is off' >/dev/null
echo 'PASS: simulated HONOR identity, genuine process death during screen-off, OS sticky recreation with new PID, handle on wake, manual Stop and Android force-stop respected.'
fi
# Exercise the separate fallback after ordinary sticky recovery was proven.
# The HONOR fixture alone returns START_NOT_STICKY when opted in; the generic release already does.
a unroot
a wait-for-device
[[ "$(a shell id -u | tr -d '\r')" == 2000 ]]
a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' >diagnostics/honor-shizuku-start.txt || true
settings
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
clear_search_if_needed
tap 'Search EdgeSwitch settings'
a shell input text shizuku%swatchdog
a shell input keyevent KEYCODE_BACK
tap 'Shizuku watchdog'
tap 'Turn on'
for _ in {1..12}; do
 if xy 'Allow all the time' >/dev/null; then tap 'Allow all the time';break;fi
 if xy 'Always allow' >/dev/null; then tap 'Always allow';break;fi
 if xy 'Allow' >/dev/null; then tap 'Allow';break;fi
 if xy 'Close' >/dev/null; then break;fi
 sleep .5
done
tap Close
# Restart explicitly to apply the fixture-only non-sticky mode.
tap 'Clear settings search'
clear_search_if_needed
tap 'Search EdgeSwitch settings'
a shell input text stop%sedgeswitch
a shell input keyevent KEYCODE_BACK
tap 'Stop EdgeSwitch'
findxy 'Sidebar is off' >/dev/null
tap 'Clear settings search'
a shell logcat -c
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
# Screen-on and genuine runtime status arm the helper after authorization.
a shell input keyevent KEYCODE_HOME
a shell input keyevent KEYCODE_SLEEP
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
wait_armed(){
 for _ in {1..45}; do
  if a shell logcat -d -s EdgeHonorWatchdog:I | grep -F 'Armed' >/dev/null;then return;fi
  sleep 1
 done
 echo 'Watchdog did not arm' >&2;return 1
}
wait_armed
# Restarting adbd with 'adb root' would terminate the shell-launched
# Shizuku server and its UserService. Keep adbd as shell and use the
# disposable userdebug emulator's su only for the simulated app kill.
[[ "$(a shell id -u | tr -d '\r')" == 2000 ]]
[[ "$(a shell su 0 id -u | tr -d '\r')" == 0 ]]
helper=$(a shell pidof "$pkg:honor_watchdog" | tr -d '\r')
[[ "$helper" =~ ^[0-9]+$ ]]
old=$(pid)
[[ "$old" =~ ^[0-9]+$ ]]
# A key event alone does not guarantee Android has delivered SCREEN_OFF yet.
# Killing the app during that transition can make ActivityManager replace the
# real SIGKILL exit reason with UNDELIVERED_BROADCAST. Wait for actual display
# OFF and sleep/doze, then settle for one second just as the sticky test above.
wait_screen_off(){
 local state
 for _ in {1..30}; do
  state=$(a shell dumpsys power | tr -d '\r')
  # Android 16 may print Display Power as a PowerManagerService object,
  # not a state string. The actual dump after its primary display OFF event
  # reports Asleep, finished wakefulness transition, HAL noninteractive and
  # released display suspend blocker. Require that coherent completed state.
  if grep -Eq '^[[:space:]]*mWakefulness=Asleep([[:space:]]|$)' <<<"$state" &&
     grep -Eq '^[[:space:]]*mWakefulnessChanging=false([[:space:]]|$)' <<<"$state" &&
     grep -Eq '^[[:space:]]*mHalInteractiveModeEnabled=false([[:space:]]|$)' <<<"$state" &&
     grep -Eq '^[[:space:]]*mHoldingDisplaySuspendBlocker=false([[:space:]]|$)' <<<"$state"; then
   sleep 1
   return
  fi
  sleep .5
 done
 echo 'Android did not finish the screen-off transition' >&2
 a shell dumpsys power >diagnostics/honor-screen-off-timeout.txt || true
 return 1
}
a shell input keyevent KEYCODE_SLEEP
wait_screen_off
# Still prove the original Sidebar is live immediately before the real signal.
[[ "$(pid)" == "$old" ]]
service
a shell su 0 kill -9 "$old"
# Establish that the separate helper wasn't killed along with the app.
if [[ ${TEST_GENERIC_WATCHDOG:-0} != 1 ]]; then a shell su 0 test -d "/proc/$helper"; fi
new=
for _ in {1..50}; do
 new=$(pid)
 if [[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]] && service;then break;fi
 sleep 1
done
[[ "$new" =~ ^[0-9]+$ && "$new" != "$old" ]]
service
if [[ ${TEST_GENERIC_WATCHDOG:-0} == 1 ]]; then
 a shell logcat -d -s EdgeHonorWatchdog:I | grep -E 'System restored sidebar|Recovery token delivered'
else
 a shell logcat -d -s EdgeHonorWatchdog:I | grep -F 'Recovery token delivered'
fi
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
wait_handle
# Deliberate OS task-manager stop (distinct from Settings force-stop) is forbidden.
settings
findxy 'Sidebar is on' >/dev/null
# Confirm recovery rearmed the watchdog rather than leaving an inert option.
clear_search_if_needed
tap 'Search EdgeSwitch settings'
a shell input text stop%sedgeswitch
a shell input keyevent KEYCODE_BACK
tap 'Stop EdgeSwitch'
findxy 'Sidebar is off' >/dev/null
sleep 15
if service;then echo 'Watchdog restarted after in-app Stop' >&2;exit 1;fi
tap 'Clear settings search'
a shell logcat -c
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
wait_armed
a shell input keyevent KEYCODE_HOME
a shell am stop-app "$pkg"
sleep 20
if service;then echo 'Watchdog restarted after task manager Stop' >&2;exit 1;fi
settings
findxy 'Sidebar is off' >/dev/null
a shell logcat -c
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
wait_armed
a shell input keyevent KEYCODE_HOME
a shell am force-stop "$pkg"
sleep 20
if service;then echo 'Watchdog restarted after force-stop' >&2;exit 1;fi
settings
findxy 'Sidebar is off' >/dev/null
echo 'PASS: non-root Shizuku fallback after genuine process death, handle restored, task-manager Stop and force-stop respected.'


# Re-enable the sidebar, then turn the watchdog off without stopping the sidebar.
a shell logcat -c
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
wait_armed
clear_search_if_needed
tap 'Search EdgeSwitch settings'
a shell input text shizuku%swatchdog
a shell input keyevent KEYCODE_BACK
tap 'Shizuku watchdog'
tap 'Turn off'
findxy 'Turn on' >/dev/null
tap Close
findxy 'Sidebar is on' >/dev/null
for _ in {1..20}; do
 if ! a shell pidof "$pkg:honor_watchdog" >/dev/null;then break;fi
 sleep .5
done
if a shell pidof "$pkg:honor_watchdog" >/dev/null;then echo 'Watchdog remained after opt-out' >&2;exit 1;fi
echo 'PASS: watchdog opt-out stops helper but leaves sidebar running.'
