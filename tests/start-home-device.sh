#!/usr/bin/env bash
# Exercise actual launcher-pinned shortcut and home-screen AppWidget on Android.
set -Eeuo pipefail
a(){ timeout 30 adb -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edgeswitch-start-home.xml >/dev/null && a exec-out cat /sdcard/edgeswitch-start-home.xml; }
diagnose(){
 echo "Home start test failed at line $1" >&2
 dump >diagnostics/start-home.xml || true
 a shell dumpsys appwidget >diagnostics/start-home-widgets.txt || true
 a shell dumpsys shortcut >diagnostics/start-home-shortcuts.txt || true
 a shell dumpsys activity activities >diagnostics/start-home-activities.txt || true
 a shell logcat -d >diagnostics/start-home-log.txt || true
}
trap 'diagnose "$LINENO"' ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
 if n.get("class")=="android.widget.EditText" and needle!="search edgeswitch settings":continue
 if any(s.casefold()==needle for s in (n.get("text",""),n.get("content-desc",""))):
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:print((l+r)//2,(t+b)//2);sys.exit(0)
sys.exit(1)
' "$1" 2>/dev/null; }
findxy(){ for _ in {1..7}; do xy "$1" && return; sleep .4; done; echo "Missing control: $1" >&2; return 1; }
tap(){ local p;p=$(findxy "$1");a shell input tap $p; }
settings(){ a shell am start -W -n "$pkg/.MainActivity" >/dev/null; }
clear_search(){ if xy 'Clear settings search' >/dev/null;then tap 'Clear settings search';fi; }
search(){
 clear_search
 tap 'Search EdgeSwitch settings'
 a shell input text "$1"
 a shell input keyevent KEYCODE_BACK
 sleep .4
}
pin(){
 for _ in {1..6};do
  for label in 'Add automatically' 'Add to Home screen' 'Add to home screen' 'Add';do
   local p
   if p=$(xy "$label");then a shell input tap $p;return;fi
  done
 done
 echo 'Missing launcher pin confirmation' >&2;return 1
}
handle(){ a shell dumpsys window windows | python3 -c '
import re,sys
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read())[1:]:
 if "EdgeSwitch handle}" in w.splitlines()[0] and ("Surface: shown=true" in w or "mDrawState=HAS_DRAWN" in w):sys.exit(0)
sys.exit(1)
'; }
wait_handle(){ for _ in {1..25};do handle&&return;sleep .4;done;return 1; }
service(){ a shell dumpsys activity services "$pkg" | grep 'ServiceRecord.*SidebarService' >/dev/null; }
stop(){
 settings
 findxy 'Sidebar is on' >/dev/null
 search stop%sedgeswitch
 tap 'Stop EdgeSwitch'
 findxy 'Sidebar is off' >/dev/null
 if service;then echo 'Sidebar did not stop' >&2;return 1;fi
 clear_search
}
assert_home(){
 local home
 home=$(a shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | tail -1 | cut -d/ -f1)
 [[ "$home" != "$pkg" && -n "$home" ]]
 for _ in {1..15};do
  if a shell dumpsys activity activities | grep -Ei "(topResumedActivity|mResumedActivity).*($home)/" >/dev/null;then return;fi
  sleep .4
 done
 echo 'Start action left the launcher rather than returning Home' >&2;return 1
}
a uninstall "$pkg" >/dev/null || true
a install --no-incremental build/emulator-app.apk
a shell wm size 1080x2400
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
# Permission and action guard: no background start from invalid launch or missing overlay access.
a shell am start -W -n "$pkg/.StartSidebarActivity" >/dev/null
if service;then echo 'Invalid action started sidebar' >&2;exit 1;fi
a shell am start -W -n "$pkg/.StartSidebarActivity" -a "$pkg.action.START_SIDEBAR" >/dev/null
sleep 2
if service;then echo 'Start ignored missing overlay permission' >&2;exit 1;fi
a shell input keyevent KEYCODE_BACK
a shell am force-stop "$pkg"
settings
tap 'Skip all tutorials'
tap 'Skip setup for now'
tap 'Continue without sidebar'
findxy 'Sidebar is off' >/dev/null
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
settings
search home%sscreen%sstart
tap 'Home-screen Start controls'
tap 'Add Start shortcut'
pin
a shell input keyevent KEYCODE_HOME
tap 'Start EdgeSwitch'
wait_handle
assert_home
# Idempotent start; tapping an already running instance never stops it.
tap 'Start EdgeSwitch'
wait_handle
assert_home
echo 'PASS: launcher-pinned Start EdgeSwitch shortcut starts exactly the sidebar, leaves Home visible, and is idempotent.'
stop
search home%sscreen%sstart
tap 'Home-screen Start controls'
tap 'Add Start widget'
pin
a shell input keyevent KEYCODE_HOME
# Launcher may allocate a new page for this widget. Locate the accessible root first.
for _ in {1..5};do
 if p=$(xy 'Start EdgeSwitch widget');then break;fi
 a shell input swipe 920 1300 180 1300 350
 sleep .6
done
# The widget root has a unique content description distinct from the shortcut.
tap 'Start EdgeSwitch widget'
wait_handle
assert_home
a shell dumpsys appwidget | grep -F "StartSidebarWidget" >/dev/null
echo 'PASS: actually pinned Android AppWidget starts sidebar from Home with no Settings screen.'
stop
a shell wm size reset
