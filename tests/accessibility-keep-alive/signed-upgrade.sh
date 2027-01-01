#!/usr/bin/env bash
set -Eeuo pipefail
apk=dist/EdgeSwitch-1.0.101.apk
sha=$(sha256sum "$apk" | awk '{print $1}')
mkdir -p diagnostics
trap 'adb logcat -d -s AndroidRuntime:E PackageInstaller:W >diagnostics/signed-upgrade-errors.txt || true' ERR
adb install --no-streaming build/previous.apk
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=214 '
adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
# Use Android PackageInstaller's real replacement transaction, not a fresh install.
adb push "$apk" /data/local/tmp/edgeswitch-new.apk
adb shell sha256sum /data/local/tmp/edgeswitch-new.apk | grep -F "$sha"
size=$(stat -c%s "$apk")
session=$(adb shell pm install-create -r -S "$size" | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
test -n "$session"
adb shell pm install-write -S "$size" "$session" base.apk /data/local/tmp/edgeswitch-new.apk | grep Success
adb shell pm install-commit "$session" | grep Success
adb shell dumpsys package za.co.edgeswitch.sidebar | grep 'versionCode=215 '
installed=$(adb shell pm path za.co.edgeswitch.sidebar | head -1 | tr -d '\r')
adb shell sha256sum "${installed#package:}" | grep -F "$sha"
echo 'PASS exact original-signed 1.0.100 -> 1.0.101 replacement and installed APK hash.'
scheduled=false
for i in $(seq 1 30);do
 adb shell dumpsys jobscheduler > diagnostics/update-upgrade-jobs.txt
 if grep -F 'za.co.edgeswitch.sidebar.UpdateCheckJob' diagnostics/update-upgrade-jobs.txt;then
  echo 'PASS background update checks preserved after real signed upgrade.'
  scheduled=true
  break
 fi
 sleep 1
done
[[ $scheduled == true ]] || { echo 'FAIL no scheduled update check after signed upgrade'; exit 1; }

adb shell wm dismiss-keyguard
adb shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
trap 'adb logcat -d -s AndroidRuntime:E PackageInstaller:W >diagnostics/signed-upgrade-errors.txt || true; dump >diagnostics/signed-upgrade-ui-error.xml || true' ERR
dump(){ adb shell uiautomator dump /sdcard/edge101-upgrade.xml >/dev/null && adb exec-out cat /sdcard/edge101-upgrade.xml; }
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1] not in ("Search EdgeSwitch settings","Search apps or services"):continue
 if (n.get("text") or "").casefold()==sys.argv[1].casefold() or (n.get("content-desc") or "").casefold()==sys.argv[1].casefold():
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$1"; }
tap(){ echo "Find native control: $1" >&2; local pt; for i in $(seq 1 8);do if pt=$(xy "$1"); then adb shell input tap $pt; return;fi;sleep .5;done;return 1; }
reach_search(){
 for i in $(seq 1 7);do
  if pt=$(xy 'Search EdgeSwitch settings');then return 0;fi
  for label in 'Continue without sidebar' 'Skip setup for now' 'Done';do
   if pt=$(xy "$label");then echo "Dismiss observed native onboarding control: $label" >&2;adb shell input tap $pt;break;fi
  done
  sleep .5
 done
 dump >diagnostics/keepalive-navigation-blocked.xml
 return 1
}
reach_search
tap 'Search EdgeSwitch settings'
adb shell input text 'Accessibility%sKeep%sAlive'
adb shell input keyevent 4
tap 'Accessibility Keep Alive'
for i in $(seq 1 8);do
 dump > diagnostics/keepalive-original-signed-ui.xml
 if grep -Fq 'Search apps or services' diagnostics/keepalive-original-signed-ui.xml;then break;fi
 sleep .5
done
python3 - <<'PY2'
import xml.etree.ElementTree as E
r=E.parse('diagnostics/keepalive-original-signed-ui.xml')
s=next(n for n in r.iter('node') if n.get('text')=='Accessibility Keep Alive' and n.get('checkable')=='true')
assert s.get('checked')=='false',s.attrib
assert any(n.get('text')=='Search apps or services' or n.get('content-desc')=='Search apps or services' for n in r.iter('node'))
print('PASS native Accessibility Keep Alive settings is searchable and master is off after original-signed upgrade.')
PY2
