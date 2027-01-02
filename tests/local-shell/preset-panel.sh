#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
a(){ timeout 90 adb -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.presetfixture/za.co.edgeswitch.fixture.PresetModeFixture
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/preset-ci.xml >/dev/null && a exec-out cat /sdcard/preset-ci.xml; }
trap 'dump > diagnostics/preset-panel.xml || true; a logcat -d -s AndroidRuntime:E EdgeSwitch:W > diagnostics/preset-panel-log.txt || true' ERR
xy(){ dump | python3 -c 'import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if any(sys.argv[1].casefold()==n.get(k,"").casefold() for k in ("text","content-desc")):
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:print((l+r)//2,(t+b)//2);break
else:sys.exit(1)' "$1" 2>/dev/null; }
tap(){ local p; for _ in {1..18};do p=$(xy "$1")&&{ a shell input tap $p; return; };sleep .25;done;echo "Missing $1";return 1; }
waittext(){ for _ in {1..20};do if dump|grep -F "$1" >/dev/null;then return;fi;sleep .25;done;echo "Missing $1";return 1; }
a install --no-incremental -r build/emulator-app.apk
a install --no-incremental -r build/emulator-shell-preset-fixture.apk
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
a push build/semantic/model.onnx /data/local/tmp/es-semantic-model.onnx
a push build/semantic/vocab.txt /data/local/tmp/es-semantic-vocab.txt
a shell chmod 644 /data/local/tmp/es-semantic-model.onnx /data/local/tmp/es-semantic-vocab.txt
open(){ a shell am force-stop "$pkg";a shell am instrument -w -e mode "$1" -e semantic "$2" "$fixture" |grep -F "PASS selected $1 $2";a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity";tap 'Search phone'; }
for mode in full compact simple horizontal;do
 open "$mode" off
 a shell input text Shell%sidentity
 waittext 'Shell identity · ADB'
 # Enter must resolve the current result, not any other command.
 a shell input keyevent KEYCODE_ENTER
 waittext 'Shows which account'
 tap 'Use command'
 waittext 'Shell identity · ready to review and run'
 ! dump|grep -F 'Exit code 0'
 echo "PASS $mode literal panel result loads exact explanation and requires separate Run"
done
for method in Exact HNSW;do
 open full "$method"
 # None of the command names or explanations contain all these words.
 a shell input text 'how%shot%sis%smy%sphone%sbattery'
 waittext 'Battery temperature · ADB'
 waittext 'Meaning match'
 tap 'Battery temperature · ADB'
 waittext 'Shows battery temperature'
 tap 'Use command'
 waittext 'Battery temperature · ready to review and run'
 ! dump|grep -F 'Exit code 0'
 echo "PASS $method real model panel meaning result loads correct preset"
done
