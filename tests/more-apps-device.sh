#!/usr/bin/env bash
# Dedicated emulator: validate the actual signed update and click every official link
# into the local synthetic browser (which displays the exact URI, sends no traffic).
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 120 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
browser=za.co.edgeswitch.webrecentsfixture
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/es-more-apps.xml >/dev/null; a exec-out cat /sdcard/es-more-apps.xml; }
trap 'dump > diagnostics/more-apps.xml || true; a shell dumpsys activity activities >diagnostics/more-apps-activities.txt || true; a logcat -d -s AndroidRuntime:E >diagnostics/more-apps-crash.txt || true' ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle,pkg=sys.argv[1:]
for n in E.parse(sys.stdin).iter("node"):
 if n.get("package")!=pkg:continue
 if n.get("class")=="android.widget.EditText" and needle!="Search EdgeSwitch settings":continue
 if not any(v==needle or needle.endswith("*") and v.startswith(needle[:-1]) for v in (n.get("text",""),n.get("content-desc",""))):continue
 l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
 if l<r and t<b:print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$1" "${2:-$pkg}"; }
waitxy(){ for _ in {1..10}; do xy "$@" && return; sleep .35; done; echo "Missing: $*" >&2; return 1; }
tap(){ local pos;pos=$(waitxy "$1");a shell input tap $pos; }
a install --no-incremental build/previous.apk
a install --no-incremental -r dist/EdgeSwitch-1.0.92.apk
a install --no-incremental build/web-recents-fixture.apk
a shell cmd role add-role-holder --user 0 android.app.role.BROWSER "$browser" 0
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
a shell am start -W -n "$pkg/.MainActivity"
waitxy "What's new in EdgeSwitch 1.0.92" >/dev/null
tap Done
tap 'Search EdgeSwitch settings'
a shell input text 'More%sapps%sby%sTebza'
a shell input keyevent KEYCODE_BACK
tap 'More apps by Tebza'
waitxy 'Tebza IR*' >/dev/null
waitxy 'More apps by Tebza' >/dev/null
dump >diagnostics/more-apps-page.xml
a exec-out screencap -p > diagnostics/more-apps-page.png
python3 - <<'PY'
import xml.etree.ElementTree as ET
text="\n".join(n.get("text","") for n in ET.parse("diagnostics/more-apps-page.xml").iter("node"))
assert all(n in text for n in ("Tebza IR","Tebza Toolbox","Smart S Launcher")),text
assert "LinkDrop" not in text,text
assert "View latest release" in text,text
PY
for pair in 'Tebza IR|PulseIR' 'Tebza Toolbox|TebzaToolbox' 'Smart S Launcher|smart-s-launcher'; do
 IFS='|' read -r name repo <<< "$pair"
 tap "$name*"
 waitxy "Normal: https://github.com/tbzmike/$repo/releases/latest" "$browser" >/dev/null
 a shell input keyevent KEYCODE_BACK
 waitxy 'Tebza IR*' >/dev/null
done
tap Back
waitxy 'Search EdgeSwitch settings' >/dev/null || waitxy 'More apps by Tebza' >/dev/null
echo 'PASS: Settings search opened local More apps page; all three public cards opened their exact HTTPS release URL in the synthetic Android browser.'
