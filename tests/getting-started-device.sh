#!/usr/bin/env bash
set -Eeuo pipefail
a(){
 local limit=25
 # The signed full APK installation may outlast a busy emulator's 25s UI
 # command timeout; the diagnostic showed PACKAGE_ADDED only after timeout.
 # Preserve every UI wait and assertion; allow only package installs longer.
 if [[ ${1:-} == install ]];then limit=120;fi
 timeout "$limit" adb -s "${EV:-emulator-5554}" "$@"
}
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/edgeswitch-onboarding.xml >/dev/null &&
    a exec-out cat /sdcard/edgeswitch-onboarding.xml; }
diagnose(){
 echo "Getting started test failed at line $1" >&2
 dump >diagnostics/getting-started.xml || true
 python3 -c 'import xml.etree.ElementTree as E; print([n.get("text") for n in E.parse("diagnostics/getting-started.xml").iter("node") if n.get("text")])' || true
 a shell dumpsys activity activities >diagnostics/getting-started-activities.txt || true
 a shell logcat -d >diagnostics/getting-started.log || true
}
trap 'diagnose "$LINENO"' ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
 if n.get("class")=="android.widget.EditText" and needle not in ("search edgeswitch settings","find a tutorial","search phone","search update log"):
  continue
 values=(n.get("text","").casefold(),n.get("content-desc","").casefold())
 if any(v==needle or needle.endswith("*") and v.startswith(needle[:-1]) for v in values):
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:
   print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$1" 2>/dev/null; }
findxy(){ for _ in {1..5}; do xy "$1" && return; sleep .35; done; echo "Could not find $1" >&2; return 1; }
tap(){ local p; p=$(findxy "$1"); a shell input tap $p; }
absent(){ if xy "$1" >/dev/null; then echo "Unexpected UI: $1" >&2; return 1; fi; }
start(){ a shell am start -W -n "$pkg/.MainActivity" >/dev/null; }
reset(){ a shell am force-stop "$pkg"; start; }
open_settings_help(){
 tap "Search EdgeSwitch settings"
 sleep .7
 a shell input text "getting%sstarted"
 sleep .4
 a shell input keyevent KEYCODE_BACK
 sleep .5
 tap "Getting started*"
 findxy "Skip all tutorials" >/dev/null
}
handle_xy(){
 a shell dumpsys window windows | python3 -c '
import re,sys
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read())[1:]:
 if "EdgeSwitch handle}" in w.splitlines()[0] and ("Surface: shown=true" in w or "mDrawState=HAS_DRAWN" in w):
  m=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",w)
  if m:
   l,t,r,b=map(int,m.groups());print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
'
}
open_panel(){
 a shell input keyevent KEYCODE_HOME
 local p=
 for _ in {1..15}; do
  if p=$(handle_xy); then break; fi
  sleep .35
 done
 [[ -n "$p" ]] || { echo "Could not find drawn sidebar handle" >&2; return 1; }
 sleep .65
 a shell input tap $p
 findxy 'Search phone' >/dev/null
}
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400

# Existing installations see the actual one-time update guide, never fresh-install onboarding.
a install --no-incremental "$1"
a install --no-incremental -r "$2"
start
findxy "What's new in EdgeSwitch 1.0.84" >/dev/null
absent 'Welcome to EdgeSwitch'
tap 'Open Screen AI settings'
findxy 'Show Screen AI tools in the sidebar' >/dev/null
a shell input keyevent KEYCODE_BACK
findxy "What's new in EdgeSwitch 1.0.84" >/dev/null
tap 'Update log · all documented releases'
findxy 'Search update log' >/dev/null
tap 'Search update log'
sleep .5
a shell input text 1.0.75
a shell input keyevent KEYCODE_BACK
tap 'v1.0.75 (2026-12-25)'
findxy 'Corrected installed/running service release identity*' >/dev/null
tap Back
findxy "What's new in EdgeSwitch 1.0.84" >/dev/null
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
tap 'Open Recents'
findxy 'Search phone' >/dev/null
# Actual panel is visible and not blocked by the update how-to activity.
a shell dumpsys window windows | grep -F 'EdgeSwitch panel}'
tap Close
findxy "What's new in EdgeSwitch 1.0.84" >/dev/null
tap Done
findxy 'Sidebar is off' >/dev/null
reset
findxy 'Sidebar is off' >/dev/null
absent "What's new in EdgeSwitch 1.0.84"
# Settings search keeps the update log and latest guide available after dismissal.
tap 'Search EdgeSwitch settings'
sleep .5
a shell input text 'Update%slog'
a shell input keyevent KEYCODE_BACK
tap 'Update log'
findxy 'Search update log' >/dev/null
tap Back
echo 'PASS: signed upgrade announced once, browsed an actual historical release, opened the real Recents panel, and reopened the persistent log from Settings.'
a uninstall "$pkg"
a install --no-incremental "$2"

# Fresh install: initial screen doesn't grant access. Skip warns and remembers.
start
findxy 'Welcome to EdgeSwitch' >/dev/null
absent "What's new in EdgeSwitch 1.0.84"
findxy 'Allow display over other apps' >/dev/null
tap 'Skip all tutorials'
tap 'Skip setup for now'
findxy 'Continue without the sidebar?' >/dev/null
tap 'Continue without sidebar'
findxy 'Sidebar is off' >/dev/null
reset
findxy 'Sidebar is off' >/dev/null
absent 'Welcome to EdgeSwitch'
open_settings_help
dump | python3 -c '
import sys,xml.etree.ElementTree as E
assert any(n.get("text")=="Skip all tutorials" and n.get("checked")=="true" for n in E.parse(sys.stdin).iter("node"))
'
tap 'Help & tutorials'
findxy 'Find a tutorial' >/dev/null
tap 'Find a tutorial'
sleep .7
a shell input text barcode
sleep .4
a shell input keyevent KEYCODE_BACK
sleep .5
tap 'QR and barcode scanner'
findxy '1. Hold the handle still*' >/dev/null
absent 'Bluetooth rules'
tap 'Back'
findxy 'Skip all tutorials' >/dev/null
echo 'PASS: searchable feature help remains available with all automatic tutorials skipped.'
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_HOME
reset
open_settings_help
findxy 'Display over apps: allowed' >/dev/null
tap 'Start sidebar'
open_panel
absent 'Tip: search your phone*'
echo 'PASS: fresh setup warned before skipping, stayed skipped, and persisted the all-tutorials opt-out.'
a uninstall "$pkg"
a install --no-incremental "$2"

# Fresh install: wait until the person chooses Start, then show a non-modal tip once.
start
findxy 'Welcome to EdgeSwitch' >/dev/null
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_HOME
reset
findxy 'Welcome to EdgeSwitch' >/dev/null
findxy 'Display over apps: allowed' >/dev/null
tap 'Start sidebar'
open_panel
findxy 'Tip: search your phone*' >/dev/null
tap 'Tip: search your phone*'
absent 'Tip: search your phone*'
a shell input keyevent KEYCODE_BACK
open_panel
absent 'Tip: search your phone*'
echo 'PASS: fresh setup started the real sidebar and showed the dismissible inline panel tip only once.'
a uninstall "$pkg"
a shell wm size reset
# The broader suite installs this same test-signed APK again. Seed only the
# onboarding choice through the UI, keeping its other permissions and settings untouched.
if [[ $# -ge 3 ]]; then
 a install --no-incremental "$3"
 start
 tap 'Skip all tutorials'
 tap 'Skip setup for now'
 tap 'Continue without sidebar'
 findxy 'Sidebar is off' >/dev/null
 a shell am force-stop "$pkg"
fi
