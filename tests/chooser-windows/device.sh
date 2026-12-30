#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
a(){ timeout 90 adb -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
source=za.co.edgeswitch.testfixture
target=za.co.edgeswitch.filehandler
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/chooser-window.xml >/dev/null && a exec-out cat /sdcard/chooser-window.xml; }
diag(){
 a shell dumpsys activity activities > diagnostics/chooser-window-tasks.txt || true
 a shell dumpsys window windows > diagnostics/chooser-window-windows.txt || true
 dump > diagnostics/chooser-window.xml || true
 python3 - <<'DIAG' || true
import xml.etree.ElementTree as E
print([(n.get('text'),n.get('content-desc'),n.get('enabled')) for n in E.parse('diagnostics/chooser-window.xml').iter('node') if n.get('text') or n.get('content-desc')])
DIAG
 a shell logcat -d -s AndroidRuntime:E EdgeSwitchWindow:V EdgeRecents:V > diagnostics/chooser-window-log.txt || true
}
trap diag ERR
xy(){
 dump | python3 -c 'import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1]!="Search EdgeSwitch settings":continue
 texts=(n.get("text",""),n.get("content-desc",""))
 needle=sys.argv[1]
 # Android framework buttons apply uppercase styling; data assertions
 # remain strictly case-sensitive, including URL query and fragment.
 if not needle.startswith(("WEB_OPEN_OK","READ_ONLY_OK","SHARE_OK")):
  texts=tuple(t.casefold() for t in texts);needle=needle.casefold()
 if any(t==needle or (sys.argv[2]=="prefix" and t.startswith(needle)) for t in texts):
  if sys.argv[3]=="enabled" and n.get("enabled")!="true": continue
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b: print((l+r)//2,(t+b)//2);break
else:sys.exit(1)' "$1" "${2:-exact}" "${3:-any}" 2>/dev/null
}
waitxy(){ for _ in {1..12};do if xy "$@";then return;fi;sleep .35;done;echo "Missing: $*" >&2; return 1; }
tap(){ local p; p=$(waitxy "$@");a shell input tap $p; }
taskid(){ a shell dumpsys activity activities | python3 -c 'import re,sys
for line in sys.stdin:
 if "Task{" in line and sys.argv[1] in line:
  m=re.search(r"#[0-9]+",line)
  if m:print(m.group(0)[1:]);break
else:sys.exit(1)' "$1"; }
begin(){
 a shell am force-stop "$source"; a shell am force-stop "$target";a shell input keyevent KEYCODE_HOME
 a shell am start -W -n "$source/.WindowSourceActivity" --es page "$1" >/dev/null
 waitxy "Original source page: $1" >/dev/null
 taskid za.co.edgeswitch.testfixture.chooserwindow
}
a install -r --no-incremental build/emulator-fixture.apk
a install -r --no-incremental build/emulator-file-handler.apk
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
if [[ "${WINDOW_NATIVE:-0}" == 1 ]];then
 python3 embedded-engine/smoke.py build/emulator-app.apk unused unused --own-only --release
 a shell settings put global enable_freeform_support 1
  a shell settings put global force_resizable_activities 1
else
 a install -r --no-incremental build/emulator-app.apk
 a shell pm clear "$pkg" >/dev/null
fi
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell am start -W -f 0x04000000 -n "$pkg/.MainActivity" >/dev/null
if [[ "${WINDOW_NATIVE:-0}" != 1 ]];then
 tap 'Skip all tutorials';tap 'Skip setup for now'
 if pos=$(xy 'Continue without sidebar');then a shell input tap $pos;fi
fi
# The authentic search result row must not be confused with its EditText.
for _ in {1..10};do
 if pos=$(xy 'Search EdgeSwitch settings');then a shell input tap $pos;break;fi
 a shell input swipe 540 400 540 1800 350
done
a shell input text Web%sand%semail%slink%srouting
tap 'Web and email link routing'
tap 'Offer EdgeSwitch for web links'
tap Done
# Normal exact link remains unchanged, no optional geometry.
id=$(begin ordinary)
tap 'Open exact link'
waitxy 'Open in popup: Fixture JW Library' prefix >/dev/null
waitxy 'Open split screen: Fixture JW Library' prefix >/dev/null
tap 'Fixture JW Library'
waitxy 'WEB_OPEN_OK https://www.jw.org/finder?wtlocale=E&docid=123#section' prefix >/dev/null
echo "PASS normal exact link and both chooser icon semantics"
if [[ "${WINDOW_NATIVE:-0}" != 1 ]];then
 id=$(begin unsupported)
 tap 'Open exact link'
 dump | python3 -c 'import sys,xml.etree.ElementTree as E
n=[x for x in E.parse(sys.stdin).iter("node") if x.get("content-desc","").startswith("Open split screen: Fixture JW Library")]
assert len(n)==1 and n[0].get("enabled")=="false",n'
 tap Cancel
 waitxy 'Original source page: unsupported' >/dev/null
 echo "PASS unsupported split disabled; cancel preserves original page"
 exit 0
fi
kind=${WINDOW_CASE:-all}
if [[ "$kind" == all || "$kind" == split || "$kind" == frozen-split ]];then
id=$(begin splitpage)
if [[ "$kind" == frozen-split ]];then a shell pm disable-user --user 0 "$target" >/dev/null;fi
tap 'Open exact link' 
tap 'Open split screen: Fixture JW Library' prefix enabled
if [[ "$kind" == frozen-split ]];then
 for i in {1..10};do
  if pos=$(xy 'Allow one-tap enable with Shizuku');then a shell input tap $pos;break;fi
  if xy 'WEB_OPEN_OK' prefix >/dev/null;then break;fi
  sleep .5
 done
fi
waitxy 'WEB_OPEN_OK https://www.jw.org/finder?wtlocale=E&docid=123#section' prefix >/dev/null
for _ in {1..15};do
 a shell dumpsys activity activities >diagnostics/chooser-link-split.txt
 if grep -E "Task\{.*#$id .*mode=multi-window" diagnostics/chooser-link-split.txt &&
    grep -E "Task\{.*$target.*mode=multi-window" diagnostics/chooser-link-split.txt;then break;fi
 sleep 1
done
grep -E "Task\{.*#$id .*mode=multi-window" diagnostics/chooser-link-split.txt
grep -E "Task\{.*$target.*mode=multi-window" diagnostics/chooser-link-split.txt
dump > diagnostics/chooser-link-split.xml
echo "PASS exact link with original source task ID in real split layout"
if [[ "$kind" == frozen-split ]];then
 a shell pm list packages -e "$target" | grep -F "package:$target"
 echo "PASS frozen target enabled, exact content and native split retained"
fi
fi
if [[ "$kind" == all || "$kind" == popup-file ]];then
a shell am force-stop "$source";a shell am force-stop "$target";a shell input keyevent KEYCODE_HOME
id=$(begin popupfile)
tap 'Open exact file'
tap 'Open in popup: Fixture Text Reader' prefix enabled
waitxy 'READ_ONLY_OK' prefix >/dev/null
for _ in {1..10};do
 a shell dumpsys activity activities >diagnostics/chooser-file-popup.txt
 if grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-file-popup.txt; then break;fi;sleep 1
done
grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-file-popup.txt
echo "PASS real popup with exact externally granted file; read-only"
fi
if [[ "$kind" == all || "$kind" == popup-share ]];then
a shell am force-stop "$source";a shell am force-stop "$target";a shell input keyevent KEYCODE_HOME
id=$(begin sharepopup)
tap 'Share exact text'
tap 'Open in popup: Fixture Text Reader' prefix enabled
waitxy 'SHARE_OK 0' prefix >/dev/null
dump | grep -F 'Exact window share content 572' >/dev/null
a shell dumpsys activity activities >diagnostics/chooser-share-popup.txt
# Give actual task move a bounded chance to settle.
for _ in {1..10};do
 a shell dumpsys activity activities >diagnostics/chooser-share-popup.txt
 if grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-share-popup.txt;then break;fi;sleep 1
done
grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-share-popup.txt
echo "PASS real popup with exact share text"
fi
