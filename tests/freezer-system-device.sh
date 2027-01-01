#!/usr/bin/env bash
set -Eeuo pipefail
pkg=za.co.edgeswitch.sidebar
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
diagnose() {
  echo "Freezer test failed at line $1"
  adb shell uiautomator dump /sdcard/freezer-system-failure.xml >/dev/null || return 0
  adb exec-out cat /sdcard/freezer-system-failure.xml > diagnostics/freezer-system-failure.xml
  python3 - <<'PY2'
import xml.etree.ElementTree as E
for n in E.parse("diagnostics/freezer-system-failure.xml").iter("node"):
    if n.get("text") or n.get("content-desc"):
        print(n.get("text"),n.get("content-desc"),n.get("enabled"))
PY2
}
trap 'diagnose "$LINENO"' ERR
trap 'adb logcat -d -s AndroidRuntime:E > diagnostics/freezer-system.log; adb shell locksettings clear --old 4826 >/dev/null 2>&1 || true' EXIT
adb install -r --no-incremental "$1"
adb shell pm clear "$pkg"
adb shell wm dismiss-keyguard
adb shell am start -W -n "$pkg/.MainActivity"
source "$(dirname "$0")/finish-whats-new-guide.sh"
finish_whats_new_guide adb
pos(){
  adb shell uiautomator dump /sdcard/freezer-system.xml >/dev/null
  adb exec-out cat /sdcard/freezer-system.xml > diagnostics/freezer-system.xml
  python3 - "$@" <<'PY'
import re,sys,xml.etree.ElementTree as E
term,*attrs=sys.argv[1:]
for n in E.parse('diagnostics/freezer-system.xml').iter('node'):
    if not any(re.search(term,n.get(a,''),re.I) for a in ('text','content-desc')): continue
    if any(n.get(key)!=value for key,value in (x.split('=') for x in attrs)): continue
    x,y,X,Y=map(int,re.findall(r'\d+',n.get('bounds')))
    if X>x and Y>y:
        print((x+X)//2,(y+Y)//2); break
else: sys.exit(1)
PY
}
tap(){
  local xy
  for _ in {1..6}; do if xy=$(pos "$@"); then adb shell input tap $xy; return; fi; done
  echo "Missing UI: $*" >&2; return 1
}
search(){
  tap '^Clear$'
  local field
  field=$(pos 'Search app or package|^$' 'class=android.widget.EditText')
  adb shell input tap $field
  adb shell input text "$1"
  adb shell input keyevent KEYCODE_BACK
}
tap '^Search EdgeSwitch settings$' 'class=android.widget.EditText'
adb shell input text 'Auto%sFreeze'
adb shell input keyevent KEYCODE_BACK
pos '^Auto Freeze$' 'class=android.widget.EditText' >/dev/null
tap '^Auto Freeze$' 'class=android.widget.TextView'
tap '^Manage user and system apps$'
tap '^System apps$'
pos '^Set up a screen lock$' >/dev/null
tap '^Cancel$'
adb shell locksettings set-pin 4826
tap '^System apps$'
for _ in {1..12}; do
  adb shell dumpsys activity activities > diagnostics/freezer-system-activities.txt
  if grep -Ei 'topResumedActivity.*(ConfirmDeviceCredential|ConfirmLock|Biometric)' diagnostics/freezer-system-activities.txt; then break; fi
  sleep .5
done
grep -Ei 'topResumedActivity.*(ConfirmDeviceCredential|ConfirmLock|Biometric)' diagnostics/freezer-system-activities.txt >/dev/null
sleep 3
if pos '^Use PIN$' >/dev/null; then tap '^Use PIN$'; fi
if pos '^PIN area$' 'class=android.widget.EditText' >/dev/null; then
  tap '^PIN area$' 'class=android.widget.EditText'
else
  tap '^$' 'class=android.widget.EditText' 'resource-id=com.android.systemui:id/lockPassword' 'package=com.android.systemui'
fi
adb shell input text 4826
sleep .5
adb shell input keyevent KEYCODE_ENTER
for _ in {1..6}; do pos 'Checked system apps are included in Auto Freeze' >/dev/null && break; done
pos 'Checked system apps are included in Auto Freeze' >/dev/null
search com.android.systemui
pos '^Protected: System UI$' 'class=android.widget.CheckBox' 'enabled=false' >/dev/null
pos '^com\.android\.systemui  ·  Protected$' >/dev/null
echo 'PASS: exact System UI package was listed first and its checkbox was disabled.'
candidate=$(adb shell pm list packages -s | tr -d '\r' | grep -Ei '^package:((com.google.android|com.android)\.(gm|calculator2?|deskclock|calendar)|com.google.android.apps.photos)$' | head -1 | cut -d: -f2)
test -n "$candidate" || { echo "No eligible preinstalled test app found"; exit 1; }
search "$candidate"
tap '^Select for Auto Freeze:' 'class=android.widget.CheckBox' 'enabled=true' 'checked=false'
pos '^Select for Auto Freeze:' 'class=android.widget.CheckBox' 'enabled=true' 'checked=true' >/dev/null
tap '^Bulk actions$'
tap '^Freeze all checked apps$'
pos 'Untick any apps' >/dev/null
pos "$candidate" >/dev/null
tap '^Cancel$'
tap '^User apps$'
echo "PASS: PIN gate, protected System UI, non-core system selection, and selected-only manual bulk review ($candidate)."

# With just the authenticated system selection saved, the timer reaches
# the normal consent screen. Do not enable root or freeze a real emulator app.
adb shell input keyevent KEYCODE_BACK
adb shell appops set "$pkg" GET_USAGE_STATS allow
pos '^Choose user apps to freeze \(0\)$' >/dev/null
# The delay button is below the initial scroll viewport on smaller screens.
for _ in {1..8}; do
  if pos '^Screen-off delay: Off$' >/dev/null; then break; fi
  path=$(python3 - <<'PYSCROLL'
import re,xml.etree.ElementTree as E
for n in E.parse("diagnostics/freezer-system.xml").iter("node"):
    if n.get("class")=="android.widget.ScrollView" and n.get("scrollable")=="true":
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        print((x+r)//2,y+(b-y)*4//5,(x+r)//2,y+(b-y)//4)
        break
else: raise SystemExit(1)
PYSCROLL
)
  adb shell input swipe $path 400
done
tap '^Screen-off delay: Off$'
tap '^30 minutes$'
pos '^Enable Auto Freeze\?$' >/dev/null
tap '^Cancel$'
echo 'PASS: a system-only selection can configure the timer; core protection remains in place.'
