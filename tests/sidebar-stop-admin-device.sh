#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 25 adb -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edgeswitch-stop.xml >/dev/null && a exec-out cat /sdcard/edgeswitch-stop.xml; }
diagnose(){
 echo "Stop/admin test failed at line $1" >&2
 dump >diagnostics/stop-admin.xml || true
 python3 -c 'import xml.etree.ElementTree as E;print([n.get("text") for n in E.parse("diagnostics/stop-admin.xml").iter("node") if n.get("text")])' || true
 a shell dumpsys device_policy >diagnostics/stop-admin-policy.txt || true
 a shell logcat -d >diagnostics/stop-admin-log.txt || true
}
trap 'diagnose "$LINENO"' ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
 if n.get("class")=="android.widget.EditText" and needle!="search edgeswitch settings":continue
 for v in (n.get("text","").casefold(),n.get("content-desc","").casefold()):
  if v==needle or needle.endswith("*") and v.startswith(needle[:-1]):
   l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
   if l<r and t<b:
    print((l+r)//2,(t+b)//2);sys.exit(0)
sys.exit(1)
' "$1" 2>/dev/null; }
findxy(){ for _ in {1..6}; do xy "$1" && return; sleep .5; done; echo "Missing control: $1" >&2; return 1; }
tap(){ local p; p=$(findxy "$1"); a shell input tap $p; }
absent(){ if xy "$1" >/dev/null; then echo "Unexpected control: $1" >&2; return 1; fi; }
settings(){ a shell am start -W -n "$pkg/.MainActivity" >/dev/null; }
search(){ if xy 'Clear settings search' >/dev/null; then clear; fi; tap 'Search EdgeSwitch settings'; sleep .4; a shell input text "$1"; sleep .4; a shell input keyevent KEYCODE_BACK; }
clear(){ tap 'Clear settings search'; }
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am force-stop "$pkg"
settings
findxy 'Start EdgeSwitch' >/dev/null
absent 'Stop EdgeSwitch'
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
absent 'Start EdgeSwitch'
absent 'Stop EdgeSwitch'
# The inactive activation control must not appear in ordinary Settings.
absent 'Activate Device Admin'
absent 'Device Admin: Off'
absent 'Device Admin: Active'
# Canceling the system opt-in leaves the app unchanged.
search device%sadmin
tap 'Activate Device Admin'
findxy 'Activate this device admin app' >/dev/null
a shell input keyevent KEYCODE_BACK
findxy 'Sidebar is on' >/dev/null
tap 'Activate Device Admin'
tap 'Activate this device admin app'
findxy 'Sidebar is on' >/dev/null
clear
# Both inactive and active states must be absent from the ordinary tabs.
absent 'Device Admin: Active'
absent 'Activate Device Admin'
search device%sadmin
findxy 'Device Admin: Active' >/dev/null
absent 'Activate Device Admin'
tap 'Device Admin: Active'
findxy 'Deactivate Device Admin' >/dev/null
tap 'Cancel'
clear
# Query the platform directly to distinguish an active admin from a saved preference.
a shell dumpsys device_policy | grep -E "$pkg/(.*\.)?EdgeSwitchAdmin"
# Android's own App info page decides whether force stop is available.
a shell am start -W -a android.settings.APPLICATION_DETAILS_SETTINGS -d "package:$pkg" >/dev/null
findxy 'Force stop' >/dev/null
dump | python3 -c '
import sys,xml.etree.ElementTree as E
for node in E.parse(sys.stdin).iter("node"):
 if node.get("text","").casefold()=="force stop" or node.get("content-desc","").casefold()=="force stop":
  print("Android App info Force stop, active Device Admin: enabled="+node.get("enabled","unknown"));break
'
a shell input keyevent KEYCODE_BACK
settings
findxy 'Sidebar is on' >/dev/null
search stop%sedgeswitch
tap 'Stop EdgeSwitch'
findxy 'Device Admin is active' >/dev/null
tap 'Cancel'
findxy 'Sidebar is on' >/dev/null
tap 'Stop EdgeSwitch'
tap 'Manage Device Admin'
findxy 'Deactivate Device Admin' >/dev/null
tap 'Cancel'
# Deactivation must be possible directly from the searchable admin status.
search device%sadmin
tap 'Device Admin: Active'
tap 'Deactivate Device Admin'
sleep 2
# Relaunch Settings without killing the running sidebar to refresh actual admin status.
a shell input keyevent KEYCODE_HOME
settings
findxy 'Sidebar is on' >/dev/null
if xy 'Stop EdgeSwitch' >/dev/null; then tap 'Stop EdgeSwitch'; else search stop%sedgeswitch; tap 'Stop EdgeSwitch'; fi
findxy 'Sidebar is off' >/dev/null
findxy 'Start EdgeSwitch' >/dev/null
absent 'Stop EdgeSwitch'
clear
absent 'Device Admin: Active'
absent 'Activate Device Admin'
absent 'Device Admin: Off'
tap 'Start EdgeSwitch'
findxy 'Sidebar is on' >/dev/null
a shell input keyevent KEYCODE_HOME
a shell am force-stop "$pkg"
settings
findxy 'Sidebar is off' >/dev/null
findxy 'Start EdgeSwitch' >/dev/null
echo 'PASS: Start only while stopped, Stop only through search, search-only activation, search-only active admin management, real optional admin consent and deactivation, deliberate stop and process-kill recovery.'
