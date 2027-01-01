#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
mkdir -p diagnostics
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.a11yfixture
second="$fixture/$fixture.Second"
a(){ timeout 65 adb "$@"; }
dump(){ a shell uiautomator dump /sdcard/keepalive-catalogue.xml >/dev/null && a exec-out cat /sdcard/keepalive-catalogue.xml; }
trap 'dump >diagnostics/catalogue-error.xml || true; a shell dumpsys accessibility >diagnostics/catalogue-accessibility.txt || true; a shell logcat -d -s EdgeKeepAliveFixture:V AndroidRuntime:E >diagnostics/catalogue-log.txt || true' ERR
xy(){ dump | python3 -c '
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1] not in ("Search EdgeSwitch settings","Search apps or services"):continue
 if (n.get("text") or "").casefold()==sys.argv[1].casefold() or (n.get("content-desc") or "").casefold()==sys.argv[1].casefold():
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if r>l and b>t: print((l+r)//2,(t+b)//2);break
else:sys.exit(1)' "$1"; }
tap(){ local p;for _ in {1..10};do if p=$(xy "$1");then a shell input tap $p;return;fi;sleep .5;done;return 1; }
a install --no-streaming build/emulator-app.apk
a install --no-streaming build/emulator-a11y-fixture.apk
a shell appops set "$fixture" ACCESS_RESTRICTED_SETTINGS allow
a shell settings put secure enabled_accessibility_services "$second"
a shell settings put secure accessibility_enabled 1
for _ in {1..30};do a shell logcat -d -s EdgeKeepAliveFixture:I >diagnostics/catalogue-service-log.txt
 if grep -F "Bound $second" diagnostics/catalogue-service-log.txt;then break;fi;sleep 1;done
grep -F "Bound $second" diagnostics/catalogue-service-log.txt
a shell dumpsys accessibility >diagnostics/catalogue-android-state.txt
grep -F "$fixture/.Second" diagnostics/catalogue-android-state.txt || grep -F "$second" diagnostics/catalogue-android-state.txt
echo "PASS: real Android system bound the manifest non-exported accessibility service"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -n "$pkg/.MainActivity"
for _ in {1..12};do
 if xy 'Search EdgeSwitch settings' >/dev/null;then break;fi
 for label in 'Continue without sidebar' 'Skip setup for now' 'Done' 'Skip all tutorials';do
  if p=$(xy "$label");then a shell input tap $p;break;fi
 done
 sleep .3
done
tap 'Search EdgeSwitch settings'
a shell input text Accessibility%sKeep%sAlive
a shell input keyevent KEYCODE_BACK
tap 'Accessibility Keep Alive'
tap 'Search apps or services'
a shell input text Second%stest%sservice
a shell input keyevent KEYCODE_BACK
sleep 2
dump >diagnostics/catalogue-result.xml
python3 - <<'PY'
import xml.etree.ElementTree as E,os
rows=[n for n in E.parse('diagnostics/catalogue-result.xml').iter('node') if n.get('text')=='Second test service' and n.get('checkable')=='true']
if os.environ.get('CATALOGUE_EXPECTED')=='absent':
 assert not rows,rows
 print('REPRODUCED: Android bound the non-exported service but published 1.0.101 omitted it from Keep Alive')
else:
 assert len(rows)==1 and rows[0].get('enabled')=='true',rows
 print('PASS: Android-recognized non-exported service is visible and individually selectable')
PY
